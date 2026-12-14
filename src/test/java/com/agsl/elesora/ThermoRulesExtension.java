package com.agsl.elesora;

import com.agsl.elesora.thermo.ThermoRulesFixture;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class ThermoRulesExtension implements BeforeAllCallback {
    @Override
    public void beforeAll(ExtensionContext context) {
        ThermoRulesFixture.install();
    }
}
