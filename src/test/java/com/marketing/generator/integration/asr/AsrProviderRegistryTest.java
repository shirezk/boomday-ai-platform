package com.marketing.generator.integration.asr;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.AsrProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsrProviderRegistryTest {

    @Test
    void resolvesConfiguredProvider() {
        AsrProvider provider = mock(AsrProvider.class);
        when(provider.provider()).thenReturn("mimo");
        AsrProperties properties = new AsrProperties();
        properties.setProvider("mimo");

        AsrProviderRegistry registry = new AsrProviderRegistry(List.of(provider), properties);
        registry.validateConfiguredProvider();

        assertSame(provider, registry.current());
        assertEquals("mimo", registry.current().provider());
    }

    @Test
    void unknownProviderThrowsBusinessException() {
        AsrProvider provider = mock(AsrProvider.class);
        when(provider.provider()).thenReturn("mimo");
        AsrProperties properties = new AsrProperties();
        properties.setProvider("missing");

        AsrProviderRegistry registry = new AsrProviderRegistry(List.of(provider), properties);

        assertThrows(IllegalStateException.class, registry::validateConfiguredProvider);
        assertThrows(BusinessException.class, () -> registry.get("missing"));
    }

    @Test
    void duplicateProviderIsRejected() {
        AsrProvider first = mock(AsrProvider.class);
        AsrProvider second = mock(AsrProvider.class);
        when(first.provider()).thenReturn("mimo");
        when(second.provider()).thenReturn("mimo");
        AsrProperties properties = new AsrProperties();

        assertThrows(IllegalStateException.class,
                () -> new AsrProviderRegistry(List.of(first, second), properties));
    }
}
