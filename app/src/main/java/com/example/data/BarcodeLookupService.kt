package com.example.data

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
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class BarcodeLookupInfo(
    val barcode: String,
    val name: String,
    val spec: String,
    val category: String,
    val suggestedZone: WarehouseZone,
    val sourceLabel: String
)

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
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "SupermarketWMS-Android/1.0 (https://openfoodfacts.org)")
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

    suspend fun lookupBarcode(rawBarcode: String): Result<BarcodeLookupInfo?> = withContext(Dispatchers.IO) {
        val barcode = rawBarcode.trim()
        if (barcode.length < 6 || barcode.any { !it.isLetterOrDigit() }) {
            return@withContext Result.success(null)
        }

        // 1. Query Open Food Facts (groceries, beverages, snacks, dairy)
        val foodResult = querySource(foodApi, barcode, "Open Food Facts 免费食品库")
        if (foodResult != null) {
            return@withContext Result.success(foodResult)
        }

        // 2. Fallback to Open Products Facts (household, daily chemicals, paper goods)
        val nonFoodResult = querySource(productsApi, barcode, "Open Products Facts 免费日百库")
        Result.success(nonFoodResult)
    }

    private suspend fun querySource(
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
