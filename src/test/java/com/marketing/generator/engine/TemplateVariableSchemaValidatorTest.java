package com.marketing.generator.engine;

import com.marketing.generator.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateVariableSchemaValidatorTest {

    @Test
    void skipsWhenSchemaBlank() {
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate("{\"a\":1}", null));
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate("{\"a\":1}", ""));
    }

    @Test
    void skipsWhenSchemaMalformed() {
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate("{\"a\":1}", "not-json"));
    }

    @Test
    void skipsWhenNoVariablesDeclared() {
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate("{}", "{\"variables\":[]}"));
    }

    @Test
    void passesWhenRequiredVariablePresentAtTopLevel() {
        String config = "{\"topic\":\"x\",\"brandName\":\"y\"}";
        String schema = "{\"variables\":[{\"name\":\"topic\",\"required\":true}]}";
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate(config, schema));
    }

    @Test
    void passesWhenRequiredVariablePresentUnderParams() {
        String config = "{\"module\":\"text\",\"params\":{\"topic\":\"x\"}}";
        String schema = "{\"variables\":[{\"name\":\"topic\",\"required\":true}]}";
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate(config, schema));
    }

    @Test
    void throwsWhenRequiredVariableMissing() {
        String config = "{\"params\":{\"other\":\"x\"}}";
        String schema = "{\"variables\":[{\"name\":\"topic\",\"required\":true}]}";
        BusinessException ex = assertThrows(BusinessException.class,
                () -> TemplateVariableSchemaValidator.validate(config, schema));
        assertTrue(ex.getMessage().contains("topic"));
    }

    @Test
    void ignoresOptionalVariables() {
        String config = "{\"params\":{}}";
        String schema = "{\"variables\":[{\"name\":\"topic\",\"required\":false}]}";
        assertDoesNotThrow(() -> TemplateVariableSchemaValidator.validate(config, schema));
    }
}
