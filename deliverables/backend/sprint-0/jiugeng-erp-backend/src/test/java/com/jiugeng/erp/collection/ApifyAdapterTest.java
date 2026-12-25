package com.jiugeng.erp.collection;
import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ApifyAdapterTest {
    final ObjectMapper json=new ObjectMapper();final Instant at=Instant.parse("2026-12-01T00:00:00Z");
    @Test void rejectsNoveltyAndCandidateBeforeAnyReservationOrPaidRequest() {
        var runs=org.mockito.Mockito.mock(ApifyRuns.class);
        var service=new ApifyAdapter(json,runs,"synthetic-token",true,new java.math.BigDecimal("3"),new java.math.BigDecimal("0.03"),new java.math.BigDecimal("0.50"),3);
        assertThat(service.kinds()).containsExactlyInAnyOrder("PRODUCT","STORE");
        for(String kind:java.util.List.of("CANDIDATE","WATCH_NOVELTY"))assertThatThrownBy(()->service.collect(new CollectionAdapter.Target(kind,"synthetic","B0TEST0001",1),"synthetic-job")).hasMessageContaining("仅支持产品监控");
        org.mockito.Mockito.verifyNoInteractions(runs);
    }
    @Test void mapsObservedFieldsWithoutInventingMissingPriceOrAvailability() throws Exception {
        var items=json.readTree("[{\"asin\":\"B0TEST0001\",\"statusMessage\":\"FOUND\",\"title\":\"Synthetic item\",\"imageUrls\":[\"https://example.com/image.jpg\"],\"rating\":4.5,\"reviewCount\":20,\"productDetails\":{\"Date First Available\":\"November 1, 2026\"}}]");
        var result=ApifyAdapter.productObservation(json,"B0TEST0001",items,at);
        assertThat(result.fields().path("imageUrl").asText()).isEqualTo("https://example.com/image.jpg");
        assertThat(result.quality()).isEqualTo("PARTIAL");assertThat(result.fields().has("price")).isFalse();assertThat(result.fields().has("availability")).isFalse();
        assertThat(result.fields().path("ratingCount").asText()).isEqualTo("20");assertThat(result.fields().path("listedAt").asText()).contains("2026");
    }
    @Test void preservesAllValidImagesInSourceOrderWithoutDuplicates() {
        var item=json.createObjectNode().put("asin","B0TEST0001").put("statusMessage","FOUND").put("title","Synthetic");
        item.putArray("imageUrls").add("javascript:invalid").add("https://example.com/one.jpg").add("https://example.com/two.jpg").add("https://example.com/one.jpg").add("https://example.com/three.jpg");
        var result=ApifyAdapter.productObservation(json,"B0TEST0001",json.createArrayNode().add(item),at);
        assertThat(result.fields().path("imageUrls")).hasSize(3);
        assertThat(result.fields().path("imageUrl").asText()).isEqualTo("https://example.com/one.jpg");
        assertThat(result.fields().path("imageUrls").get(2).asText()).isEqualTo("https://example.com/three.jpg");
        item.putArray("imageUrls");
        var missing=ApifyAdapter.productObservation(json,"B0TEST0001",json.createArrayNode().add(item),at);
        assertThat(missing.fields().has("imageUrls")).isFalse();
    }
    @Test void handlesUsDollarSymbolAndAboutProductLabelsWithoutInventingZeroReviews() throws Exception {
        var item=json.createObjectNode().put("asin","B0TEST0001").put("statusMessage","FOUND").put("title","Synthetic").put("currency","$").put("price",12.99).put("rating",0).put("reviewCount",0);
        item.putArray("aboutProduct").addObject().put("label","Brand").put("value","Synthetic brand");
        var result=ApifyAdapter.productObservation(json,"B0TEST0001",json.createArrayNode().add(item),at);
        assertThat(result.fields().path("price").decimalValue()).isEqualByComparingTo("12.99");
        assertThat(result.fields().path("brand").asText()).isEqualTo("Synthetic brand");
        assertThat(result.fields().has("rating")).isFalse();assertThat(result.fields().has("ratingCount")).isFalse();
    }
    @Test void blockedAndWrongAsinNeverReplaceBaseline() throws Exception {
        var blocked=json.readTree("[{\"asin\":\"B0TEST0001\",\"statusMessage\":\"BLOCKED\"}]");
        assertThatThrownBy(()->ApifyAdapter.productObservation(json,"B0TEST0001",blocked,at)).isInstanceOf(CollectionAdapter.CollectionFailure.class);
        assertThatThrownBy(()->ApifyAdapter.productObservation(json,"B0TEST0002",blocked,at)).hasMessageContaining("不一致");
    }
    @Test void missingTitleDoesNotDiscardAnIdentifiedSellerProduct() throws Exception {
        var result=ApifyAdapter.storeObservation(json,"SYNTHETIC",json.readTree(
            "[{\"seller_id\":\"SYNTHETIC\",\"asin\":\"B0TEST0001\",\"product_title\":null}]"),at);
        assertThat(result.fields().at("/products/0/title").asText()).isEqualTo("B0TEST0001");
    }
    @Test void distinguishesExplicitZeroFromAnUnknownRatingCount() throws Exception {
        var rows=json.readTree("""
            [{"seller_id":"SYNTHETIC","asin":"B0TEST0001","product_num_ratings":0,"product_star_rating":"0"},
             {"seller_id":"SYNTHETIC","asin":"B0TEST0002","product_num_ratings":null}]
            """);
        var result=ApifyAdapter.storeObservation(json,"SYNTHETIC",rows,at).fields();
        assertThat(result.at("/products/0/ratingCount").asInt(-1)).isZero();
        assertThat(result.at("/products/0/rating").isMissingNode()).isTrue();
        assertThat(result.at("/products/1/ratingCount").isMissingNode()).isTrue();
    }
    @Test void sellerResultsAreDeduplicatedAndNeverProveDelisting() throws Exception {
        var items=json.readTree("[{\"seller_id\":\"SYNTHETIC\",\"asin\":\"B0TEST0001\",\"product_title\":\"Synthetic\",\"product_price\":\"$12.99\",\"currency\":\"USD\"}]");
        var result=ApifyAdapter.storeObservation(json,"SYNTHETIC",items,at);
        assertThat(result.fields().path("inventoryComplete").asBoolean()).isFalse();
        assertThat(result.fields().path("coverage").asText()).isEqualTo("APIFY_NEWEST_WINDOW");
        assertThat(result.fields().path("products").get(0).path("price").decimalValue()).isEqualByComparingTo("12.99");
        assertThatThrownBy(()->ApifyAdapter.storeObservation(json,"ANOTHER",items,at)).hasMessageContaining("来源不符");
    }
}
