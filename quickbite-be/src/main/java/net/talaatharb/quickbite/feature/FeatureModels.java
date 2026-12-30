package net.talaatharb.quickbite.feature;

final class FeatureModels {
	private FeatureModels() {}

	record Flag(String name, boolean enabled) {}

	record CreateFlag(String name, Boolean enabled) {}

	record SetFlag(Boolean enabled) {}
}
