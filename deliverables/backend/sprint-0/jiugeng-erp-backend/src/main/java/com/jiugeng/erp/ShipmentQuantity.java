package com.jiugeng.erp;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.io.IOException;
import java.math.BigDecimal;

/** Shared by customer-order allocations and the shipment worklists. */
public final class ShipmentQuantity {
    private static final BigDecimal LIMIT = new BigDecimal("1000000000");

    private ShipmentQuantity() {}

    public static boolean valid(BigDecimal value) {
        // DECIMAL(13,3) reads whole units back as e.g. 1.000.
        return value != null && value.signum() > 0 && value.compareTo(LIMIT) < 0
                && value.stripTrailingZeros().scale() <= 0;
    }

    /** Prevent Jackson from truncating a fractional box count before bean validation. */
    public static final class BoxCount extends JsonDeserializer<Integer> {
        @Override public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
                throw JsonMappingException.from(parser, "箱数须为正整数");
            return parser.getIntValue();
        }
    }
}
