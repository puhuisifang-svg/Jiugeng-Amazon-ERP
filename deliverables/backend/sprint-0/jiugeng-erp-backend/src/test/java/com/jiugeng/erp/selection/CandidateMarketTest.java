package com.jiugeng.erp.selection;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CandidateMarketTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void fillOnlyGapsAfterOriginalSourcesWithoutMutatingEither(){
        var observation=json.createObjectNode().put("observedAt","2026-12-02T00:00:00Z").put("rating",0).put("ratingCount","—");
        var monitor=json.createObjectNode().put("observedAt","2026-12-01T00:00:00Z").put("price",12).put("currency","USD").put("monitoredSales",0);
        var data=json.createObjectNode().put("site","US").put("asin","B0DEMO0001").put("price",22).put("rating",5).put("purchases","50+")
            .put("ratingCount",72).put("subBsr",3).put("bsr",200).put("observedAt","2026-12-03T00:00:00Z");
        var base=CandidateDesk.latest(observation,monitor);
        var merged=CandidateMarket.supplement(base,"B0DEMO0001",data);
        assertThat(merged.path("price").asInt()).isEqualTo(12);
        assertThat(merged.path("rating").asInt(-1)).isZero();
        assertThat(merged.path("salesValue").asInt(-1)).isZero();
        assertThat(merged.path("ratingCount").asInt()).isEqualTo(72);
        assertThat(merged.path("rank").asText()).isEqualTo("#3 小类");
        assertThat(merged.path("oalurFields").toString()).isEqualTo("[\"ratingCount\",\"rank\"]");
        assertThat(merged.path("oalurObservedAt")).isEqualTo(data.path("observedAt"));
        assertThat(base.has("rank")).isFalse();
        assertThat(CandidateMarket.supplement(base,"B0DEMO0002",data)).isEqualTo(base);
        assertThat(CandidateMarket.eligible(json.createObjectNode().put("market","CA"))).isFalse();
        assertThat(CandidateMarket.eligible(json.createObjectNode().put("platform","Other"))).isFalse();
    }
    @Test void galleryPrecedesFallbackAndMissingBulletsAreSupplemented(){
        var raw=json.createObjectNode().put("imageUrl","—");
        raw.putArray("imageUrls").add("https://example.invalid/original.jpg");
        raw.putArray("bullets").add("—");
        var data=json.createObjectNode().put("site","US").put("asin","B0DEMO0001").put("imageUrl","https://m.media-amazon.com/images/I/demo.jpg");
        data.putArray("bullets").add("demo point");
        var enriched=CandidateMarket.supplement(raw,"B0DEMO0001",data);
        assertThat(enriched.path("imageUrl").asText()).endsWith("original.jpg");
        assertThat(enriched.path("oalurImageUrl").asText()).endsWith("demo.jpg");
        assertThat(enriched.at("/bullets/0").asText()).isEqualTo("demo point");
        raw.remove("imageUrls");
        assertThat(CandidateMarket.supplement(raw,"B0DEMO0001",data).path("imageUrl").asText()).endsWith("demo.jpg");
        assertThat(raw.path("imageUrl").asText()).isEqualTo("—");
    }
    @Test void noOriginalNeverTreatsParentSalesAsChildOrRatingsAsReviews(){
        var data=json.createObjectNode().put("site","US").put("asin","B0DEMO0001").put("ratingCount",0).put("sales30",124);
        var merged=CandidateMarket.supplement(json.createObjectNode(),"B0DEMO0001",data);
        assertThat(merged.has("salesValue")).isFalse();
        assertThat(merged.has("reviewCount")).isFalse();
        assertThat(merged.path("ratingCount").asInt(-1)).isZero();
    }
}
