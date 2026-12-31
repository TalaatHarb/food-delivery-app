package net.talaatharb.quickbite;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleBoundaryTests {
	@Test
	void modulesUseOnlyEachOthersPublicTypesWithoutCycles() {
		ApplicationModules.of(QuickbiteBeApplication.class).verify();
	}
}
