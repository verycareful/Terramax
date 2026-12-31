// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.util.Map;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

/** Tells Forge about the patches. The jar's manifest names this class. */
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.Name("Terramax tall worlds")
// Past 1000 Forge has already given the game's classes their stable names.
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions("com.fury.terramax.height.patch")
public final class HeightPlugin implements IFMLLoadingPlugin {
	private static final String TRANSFORMER = "com.fury.terramax.height.patch.HeightTransformer";

	@Override
	public String[] getASMTransformerClass() {
		return new String[] {TRANSFORMER};
	}

	@Override
	public String getModContainerClass() {
		return null;
	}

	@Override
	public String getSetupClass() {
		return null;
	}

	@Override
	public void injectData(Map<String, Object> data) {
	}

	@Override
	public String getAccessTransformerClass() {
		return null;
	}
}
