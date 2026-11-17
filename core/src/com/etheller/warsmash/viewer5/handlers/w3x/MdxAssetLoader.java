package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;

public interface MdxAssetLoader {
	public MdxModel loadModelMdx(final String path);

	/** A model that draws nothing, for units without art ("_"); null where the loader has none. */
	public default MdxModel loadEmptyModel() {
		return null;
	}

	public ArgbImage loadPathingTexture(String pathingTexture);
}
