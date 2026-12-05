package com.example.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class BarcodeLookupInfo(
    val barcode: String,
    val name: String,
    val spec: String,
    val category: String,
    val suggestedZone: WarehouseZone,
    val sourceLabel: String,
    val supplierName: String = ""
)

// --- 1. Chinese 69-Barcode API (RollTools / mxnzp.com synced with CN GS1/GDS data) ---
private data class ChinaBarcodeResponse(
    val code: Int? = null,
    val msg: String? = null,
    val data: ChinaBarcodeData? = null
)

private data class ChinaBarcodeData(
    val goodsName: String? = null,
    val barcode: String? = null,
    val price: String? = null,
    val brand: String? = null,
    val supplier: String? = null,
    val standard: String? = null
)

private interface ChinaBarcodeApi {
    @GET("api/barcode/goods/details")
    suspend fun getProductDetails(
        @Query("barcode") barcode: String,
        @Header("app_id") appId: String,
        @Header("app_secret") appSecret: String
    ): Response<ChinaBarcodeResponse>
}

// --- 2. Open Food / Products Facts (Zero-key international & China fallback) ---
private data class OpenFactsResponse(
    val status: Int? = null,
    val product: OpenFactsProduct? = null
)

private data class OpenFactsProduct(
    @Json(name = "product_name_zh") val productNameZh: String? = null,
    @Json(name = "product_name") val productName: String? = null,
    val brands: String? = null,
    val quantity: String? = null,
    @Json(name = "categories_tags") val categoriesTags: List<String>? = null
)

private interface OpenFactsApi {
    @GET("api/v2/product/{barcode}.json")
    suspend fun getProduct(
        @Path("barcode") barcode: String,
        @Query("fields") fields: String = "product_name,product_name_zh,brands,quantity,categories_tags"
    ): Response<OpenFactsResponse>
}

object BarcodeLookupService {
    private const val CHINA_GDS_OFFICIAL_URL = "https://www.gds.org.cn/"

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "SupermarketWMS-Android/2.0")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val chinaBarcodeApi: ChinaBarcodeApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.mxnzp.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ChinaBarcodeApi::class.java)
    }

    private val foodApi: OpenFactsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://world.openfoodfacts.org/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenFactsApi::class.java)
    }

    private val productsApi: OpenFactsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://world.openproductsfacts.org/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenFactsApi::class.java)
    }

    fun isChinaApiConfigured(): Boolean {
        val appId = BuildConfig.BARCODE_API_APP_ID.trim()
        val appSecret = BuildConfig.BARCODE_API_APP_SECRET.trim()
        return appId.isNotEmpty() &&
            appSecret.isNotEmpty() &&
            !appId.startsWith("YOUR_") &&
            !appSecret.startsWith("YOUR_")
    }

    /**
     * Copies the barcode to clipboard and opens the official China Goods Information Service Platform
     * (中国商品信息服务平台 / 中国物品编码中心 gds.org.cn) for instant manual verification.
     */
    fun openChinaGdsOfficialLookup(context: Context, barcode: String) {
        val trimmed = barcode.trim()
        if (trimmed.isNotEmpty()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("商品条码", trimmed))
            Toast.makeText(
                context,
                "已复制条码 $trimmed，打开中国商品信息服务平台后可直接粘贴查询",
                Toast.LENGTH_LONG
            ).show()
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(CHINA_GDS_OFFICIAL_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "未找到可用浏览器，请手动访问 gds.org.cn", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun lookupBarcode(rawBarcode: String): Result<BarcodeLookupInfo?> = withContext(Dispatchers.IO) {
        val barcode = rawBarcode.trim()
        if (barcode.length < 6 || barcode.any { !it.isLetterOrDigit() }) {
            return@withContext Result.success(null)
        }

        // 1. Priority: Chinese 69-barcode API (when configured via Secrets panel)
        if (isChinaApiConfigured()) {
            val chinaResult = queryChinaBarcodeApi(barcode)
            if (chinaResult != null) {
                return@withContext Result.success(chinaResult)
            }
        }

        // 2. Fallback: Open Food Facts (groceries, beverages, snacks, dairy)
        val foodResult = queryOpenFactsSource(foodApi, barcode, "Open Food Facts 免费食品库")
        if (foodResult != null) {
            return@withContext Result.success(foodResult)
        }

        // 3. Fallback: Open Products Facts (household, daily chemicals, paper goods)
        val nonFoodResult = queryOpenFactsSource(productsApi, barcode, "Open Products Facts 免费日百库")
        Result.success(nonFoodResult)
    }

    private suspend fun queryChinaBarcodeApi(barcode: String): BarcodeLookupInfo? {
        return runCatching {
            val response = chinaBarcodeApi.getProductDetails(
                barcode = barcode,
                appId = BuildConfig.BARCODE_API_APP_ID.trim(),
                appSecret = BuildConfig.BARCODE_API_APP_SECRET.trim()
            )
            if (!response.isSuccessful) return@runCatching null
            val body = response.body() ?: return@runCatching null
            if (body.code != 1 || body.data == null) return@runCatching null

            val item = body.data
            val rawName = item.goodsName?.trim().takeIf { !it.isNullOrBlank() } ?: return@runCatching null
            val brand = item.brand?.trim().orEmpty()
            val fullName = if (brand.isNotBlank() && !rawName.contains(brand, ignoreCase = true)) {
                "$brand $rawName"
            } else {
                rawName
            }
            val (category, zone) = inferCategoryAndZone(emptyList(), fullName)
            BarcodeLookupInfo(
                barcode = barcode,
                name = fullName,
                spec = item.standard?.trim().orEmpty(),
                category = category,
                suggestedZone = zone,
                sourceLabel = "中国69条码库",
                supplierName = item.supplier?.trim().orEmpty()
            )
        }.getOrNull()
    }

    private suspend fun queryOpenFactsSource(
        api: OpenFactsApi,
        barcode: String,
        sourceLabel: String
    ): BarcodeLookupInfo? {
        return runCatching {
            val response = api.getProduct(barcode)
            if (!response.isSuccessful) return@runCatching null
            val body = response.body() ?: return@runCatching null
            if (body.status != 1 || body.product == null) return@runCatching null

            val p = body.product
            val rawName = p.productNameZh?.trim().takeIf { !it.isNullOrBlank() }
                ?: p.productName?.trim().takeIf { !it.isNullOrBlank() }
                ?: return@runCatching null

            val brand = p.brands?.split(",")?.firstOrNull()?.trim().orEmpty()
            val fullName = if (brand.isNotBlank() && !rawName.contains(brand, ignoreCase = true)) {
                "$brand $rawName"
            } else {
                rawName
            }

            val (category, zone) = inferCategoryAndZone(p.categoriesTags.orEmpty(), fullName)
            BarcodeLookupInfo(
                barcode = barcode,
                name = fullName,
                spec = p.quantity?.trim().orEmpty(),
                category = category,
                suggestedZone = zone,
                sourceLabel = sourceLabel
            )
        }.getOrNull()
    }

    private fun inferCategoryAndZone(
        tags: List<String>,
        name: String
    ): Pair<String, WarehouseZone> {
        val joined = (tags.joinToString(" ") + " " + name).lowercase()
        return when {
            listOf("milk", "dairy", "yogurt", "cheese", "fresh", "奶", "乳", "酸奶", "肉", "蛋", "生鲜")
                .any { joined.contains(it) } -> "生鲜乳品" to WarehouseZone.ZONE_A

            listOf("beverage", "drink", "water", "tea", "coffee", "juice", "soda", "cola", "beer", "酒", "茶", "水", "饮料", "可乐", "咖啡")
                .any { joined.contains(it) } -> "酒水饮料" to WarehouseZone.ZONE_C

            listOf("snack", "biscuit", "cookie", "chip", "chocolate", "candy", "饼干", "薯片", "零食", "巧克力", "糖")
                .any { joined.contains(it) } -> "休闲零食" to WarehouseZone.ZONE_D

            listOf("rice", "noodle", "oil", "sauce", "flour", "grain", "米", "面", "油", "酱", "醋", "调料", "粮")
                .any { joined.contains(it) } -> "粮油副食" to WarehouseZone.ZONE_B

            listOf("paper", "tissue", "soap", "shampoo", "detergent", "clean", "纸", "洗", "皂", "牙膏", "清洁")
                .any { joined.contains(it) } -> "日化百货" to WarehouseZone.ZONE_E

            else -> "粮油副食" to WarehouseZone.ZONE_B
        }
    }
}
