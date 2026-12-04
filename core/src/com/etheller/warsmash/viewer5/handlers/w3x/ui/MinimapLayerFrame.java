package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.Consumer;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * Where the minimap is drawn among the frames of the interface: over the console, under the frames made after it, as
 * the minimap frame of the game is. The minimap itself is no frame, so this one draws it in its turn.
 */
final class MinimapLayerFrame extends AbstractRenderableFrame {
	private final Consumer<SpriteBatch> renderMinimap;

	MinimapLayerFrame(final UIFrame parent, final Consumer<SpriteBatch> renderMinimap) {
		super("SmashMinimapLayer", parent);
		this.renderMinimap = renderMinimap;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		this.renderMinimap.accept(batch);
	}
}
