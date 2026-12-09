package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ShortWritingSpecTest {
    private final ObjectMapper json = new ObjectMapper();

    private ShortWritingSpec.Problem problem(String items) throws Exception {
        var spec = json.readTree("{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"PARAGRAPH\","
                + "\"minWords\":10,\"maxWords\":40,\"checklist\":[" + items + "]}");
        return ShortWritingSpec.problem(spec, Set.of("KP_A", "KP_B"));
    }

    private static String item(String code, String point, String required) {
        return "{\"code\":\"" + code + "\",\"criterion\":\"Does it\",\"knowledgePointCode\":\"" + point + "\""
                + (required == null ? "" : ",\"required\":" + required) + "}";
    }

    @Test
    void anItemWithoutTheFlagIsRequiredAndAnOptionalOneMayJoinIt() throws Exception {
        assertNull(problem(item("A", "KP_A", null) + "," + item("B", "KP_A", "false")));
    }

    @Test
    void everyPointNeedsARequiredItem() throws Exception {
        assertEquals(ShortWritingSpec.Problem.CHECKLIST,
                problem(item("A", "KP_A", "true") + "," + item("B", "KP_B", "false")));
    }

    @Test
    void theFlagMustBeABoolean() throws Exception {
        assertEquals(ShortWritingSpec.Problem.CHECKLIST, problem(item("A", "KP_A", "\"no\"")));
    }
}
