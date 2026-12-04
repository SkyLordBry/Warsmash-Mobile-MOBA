package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_EDITION;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MUSIC;

import java.io.File;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.BuildOrigin;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The main menu (Home), and the frame every page shares: the backdrop, the rail, the logo, the profile and on the
 * tablet the footer.
 */
final class HomePage extends LauncherViews {
	HomePage(final LauncherActivity activity) {
		super(activity);
	}

	/** The main menu scene of the chosen edition, as the engine's menu shows it, over the free area. */
	private BackdropView editionScene(final boolean roc) {
		return this.activity.sceneBackdrop(roc ? "mainmenu" : "mainmenu_tft", sceneStill(), LauncherActivity.LAYER_PAGE,
				roc ? "GlueSpriteLayerBackground_V0" : "GlueSpriteLayerBackground_V1", "GlueSpriteLayerBackground",
				null, roc ? 0 : 1);
	}

	/**
	 * Everything the launcher pages share: the backdrop, the rail with the shown page's entry pressed, the logo, the
	 * profile and on the tablet Quit and the footer. Home passes no selected entry and gets its scene undimmed.
	 */
	FrameLayout shell(final int selected) {
		return shell(selected, true);
	}

	/**
	 * @param editionScene false for a page that puts its own scene behind it (the campaign pages), which the shell
	 *                     must not cover, since a live scene is drawn behind the window; the others show the animated
	 *                     main menu scene of the chosen edition, Home as it is and the rest dimmed
	 */
	FrameLayout shell(final int selected, final boolean editionScene) {
		this.activity.art = new SkinCache.Art(this.activity.cache);
		final LauncherBoard b = this.activity.board;
		final boolean home = selected < 0;
		final boolean roc = "roc".equals(this.activity.preferences.getString(KEY_EDITION, "tft"));
		final FrameLayout view = new FrameLayout(this.activity);
		if (editionScene) {
			view.addView(editionScene(roc), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			if (!home) {
				final View scrim = new View(this.activity);
				scrim.setBackgroundColor(Color.argb(0x73, 0, 0, 0));
				view.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
			}
		}

		final View rail = new View(this.activity);
		final Bitmap stone = this.activity.art.bitmap(SkinArt.RAIL_BACKGROUND);
		if (stone != null) {
			rail.setBackground(new LauncherKit.CoverDrawable(stone, 0.5f, Color.argb(0x33, 0, 0, 0)));
		}
		else {
			rail.setBackground(gradient(false, new int[] { Color.argb(0xDB, 0, 0, 0), Color.argb(0xB3, 0, 0, 0) },
					null));
		}
		place(view, rail, 0, 0, b.railW - 6, b.height);
		final View railEdge = new View(this.activity);
		railEdge.setBackgroundColor(
				this.activity.art.reforged() ? Color.rgb(0x6A, 0x65, 0x5C) : Color.rgb(0x2C, 0x24, 0x16));
		place(view, railEdge, b.railW - 6, 0, 6, b.height);

		final ImageView logo = new ImageView(this.activity);
		logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
		logo.setImageBitmap(this.activity.art.bitmap(roc ? SkinArt.LOGO_ROC : SkinArt.LOGO_TFT));
		// On Home the logo switches the edition; elsewhere it leads back to Home.
		logo.setContentDescription(getString(home ? R.string.launcher_logo_edition : R.string.launcher_logo_home));
		onTap(logo, false, v -> {
			if (home) {
				final String edition = roc ? LauncherKeys.EDITION_TFT : LauncherKeys.EDITION_ROC;
				this.activity.preferences.edit().putString(KEY_EDITION, edition).apply();
				// The campaigns follow the edition in game data that list them per edition.
				this.activity.catalog.setEdition(edition);
				this.activity.campaigns = null;
				this.activity.profilePage.editionChanged();
			}
			showHome();
		});
		if (b.tablet) {
			// Only Home darkens the top of the rail under the logo; the other pages show the rail's stone.
			final View shade = new View(this.activity);
			shade.setVisibility(home ? View.VISIBLE : View.GONE);
			shade.setBackground(gradient(true, new int[] { Color.BLACK, Color.BLACK, Color.TRANSPARENT },
					new float[] { 0, 0.82f, 1 }));
			place(view, shade, 0, 0, b.railW - 6, b.logoY + b.logoH + 30);
			place(view, logo, b.logoX, b.logoY, b.logoW, b.logoH);
		}

		for (int i = 0; i < LauncherActivity.RAIL.length; i++) {
			final int entry = i;
			final boolean open = true;
			addHolder(view, glue(LauncherActivity.RAIL[i]),
					b.holderY + (i * b.holderPitch), i == selected,
					open ? v -> this.activity.openEntry(entry) : null, entry == LauncherActivity.RAIL_LAN);
		}
		if (b.quitY >= 0) {
			addHolder(view, glue("KEY_QUIT"), b.quitY, false, v -> this.activity.dialogs.showExit());
			addFooter(view);
		}
		addProfile(view);
		if (home) {
			addBuildBadge(view);
		}
		if (!b.tablet) {
			// On the phone the logo sits in the top bar, over everything.
			place(view, logo, b.logoX, b.logoY, b.logoW, b.logoH);
		}
		return view;
	}

	/** Without a recorded first frame: dark until the live scene shows, the generic screen when none will. */
	Drawable sceneStill() {
		return this.activity.animated() && (this.activity.renderer != null) ? new ColorDrawable(Color.BLACK)
				: pageBackground();
	}

	/** Behind the other pages: the generic loading screen (Reforged: its home screen) under a scrim. */
	private Drawable pageBackground() {
		final Bitmap generic = this.activity.art.bitmap(SkinArt.BACKGROUND);
		if (generic != null) {
			return new LauncherKit.CoverDrawable(generic, 0.5f, Color.argb(0x73, 0, 0, 0));
		}
		return new ColorDrawable(Color.rgb(0x07, 0x0A, 0x18));
	}

	/**
	 * A menu entry as the original main menu draws it: the holder frame with the blue button in its middle. The
	 * Reforged menu has no holders; its blue button fills most of the place.
	 */
	private void addHolder(final FrameLayout parent, final String label, final float y, final boolean selected,
			final View.OnClickListener listener) {
		addHolder(parent, label, y, selected, listener, false);
	}

	private void addHolder(final FrameLayout parent, final String label, final float y, final boolean selected,
			final View.OnClickListener listener, final boolean lan) {
		final LauncherBoard b = this.activity.board;
		final FrameLayout holder = new FrameLayout(this.activity);
		final Bitmap frame = this.activity.art.bitmap(SkinArt.HOLDER);
		final boolean held = (frame != null) && !this.activity.art.reforged();
		if (held) {
			final ImageView image = new ImageView(this.activity);
			image.setScaleType(ImageView.ScaleType.FIT_XY);
			image.setImageBitmap(frame);
			holder.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		}
		final float buttonH = b.holderH * (held ? 0.594f : 0.72f);
		final LauncherKit.GlueButton button = new LauncherKit.GlueButton(this.activity, this.activity.art, px(buttonH),
				b.holderH * 0.594f * 0.52f * this.activity.scale);
		button.setText(LauncherKit.glueText(label));
		button.setDuplicateParentStateEnabled(true);
		if (held) {
			place(holder, button, b.holderW * 0.0455f, b.holderH * 0.188f, b.holderW * 0.909f, buttonH);
		}
		else {
			place(holder, button, b.holderW * 0.04f, b.holderH * 0.14f, b.holderW * 0.92f, buttonH);
		}
		holder.setSelected(selected);
		if (listener != null) {
			holder.setClickable(true);
			onTap(holder, true, listener);
		}
		else {
			holder.setEnabled(false);
			button.setEnabled(false);
		}
		holder.setContentDescription(LauncherKit.glueText(label).toString());
		place(parent, holder, b.holderX, y, b.holderW, b.holderH);
		if (lan) {
			// The lobby changed while another page was shown: the entry lights as the in-game Quests button does.
			// ... and with the star its flash is made of (glowstar, from the game data when it is prepared).
			final FrameLayout glow = new FrameLayout(this.activity);
			final View tint = new View(this.activity);
			tint.setBackgroundColor(Color.argb(0x3C, 0xFF, 0xE0, 0x80));
			glow.addView(tint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			final Bitmap starArt = glowStar();
			final float gw = held ? b.holderW * 0.909f : b.holderW * 0.92f;
			for (int i = 0; i < 2; i++) {
				final ImageView star = new ImageView(this.activity);
				star.setScaleType(ImageView.ScaleType.FIT_XY);
				star.setImageBitmap(starArt);
				star.setAlpha(i == 0 ? 0.9f : 0.7f);
				final float size = buttonH * (i == 0 ? 1.3f : 0.9f);
				place(glow, star, (gw * (i == 0 ? 0.08f : 0.88f)) - (size / 2), (buttonH - size) / 2, size, size);
			}
			glow.setVisibility(View.INVISIBLE);
			glow.setClickable(false);
			if (held) {
				place(holder, glow, b.holderW * 0.0455f, b.holderH * 0.188f, b.holderW * 0.909f, buttonH);
			}
			else {
				place(holder, glow, b.holderW * 0.04f, b.holderH * 0.14f, b.holderW * 0.92f, buttonH);
			}
			final View dot = new View(this.activity);
			final android.graphics.drawable.GradientDrawable round = new android.graphics.drawable.GradientDrawable();
			round.setShape(android.graphics.drawable.GradientDrawable.OVAL);
			round.setColor(Color.rgb(0xFC, 0xD3, 0x12));
			dot.setBackground(round);
			dot.setVisibility(View.INVISIBLE);
			dot.setClickable(false);
			place(holder, dot, b.holderW * 0.93f, b.holderH * 0.1f, 18, 18);
			this.lanGlow = glow;
			this.lanDot = dot;
		}
	}

	/** The Quests button's star from the prepared art, else one drawn alike: a soft light with four points. */
	private Bitmap glowStar() {
		final Bitmap art = this.activity.art.bitmap(SkinArt.GLOWSTAR);
		if (art != null) {
			return art;
		}
		final int size = 64;
		final Bitmap star = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
		final android.graphics.Canvas canvas = new android.graphics.Canvas(star);
		final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
		paint.setShader(new android.graphics.RadialGradient(size / 2f, size / 2f, size / 2f,
				new int[] { Color.argb(0xE0, 0xFF, 0xF0, 0xC0), Color.argb(0x50, 0xFF, 0xE0, 0x80),
					Color.argb(0, 0xFF, 0xE0, 0x80) }, new float[] { 0, 0.35f, 1 }, android.graphics.Shader.TileMode.CLAMP));
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
		paint.setShader(null);
		paint.setColor(Color.argb(0xC0, 0xFF, 0xF8, 0xE0));
		final android.graphics.Path points = new android.graphics.Path();
		points.moveTo(size / 2f, 0);
		points.lineTo((size / 2f) + 4, (size / 2f) - 4);
		points.lineTo(size, size / 2f);
		points.lineTo((size / 2f) + 4, (size / 2f) + 4);
		points.lineTo(size / 2f, size);
		points.lineTo((size / 2f) - 4, (size / 2f) + 4);
		points.lineTo(0, size / 2f);
		points.lineTo((size / 2f) - 4, (size / 2f) - 4);
		points.close();
		canvas.drawPath(points, paint);
		return star;
	}

	private View lanGlow;
	private View lanDot;

	/** The LAN entry of the shown rail: lit while it flashes, with a still dot for chat. */
	void setLanAttention(final boolean lit, final boolean chat) {
		if (this.lanGlow != null) {
			this.lanGlow.setVisibility(lit ? View.VISIBLE : View.INVISIBLE);
		}
		if (this.lanDot != null) {
			this.lanDot.setVisibility(chat ? View.VISIBLE : View.INVISIBLE);
		}
	}

	void showHome() {
		final FrameLayout view = shell(-1);
		this.activity.setPage(view, LauncherActivity.PAGE_HOME);
		if (!this.activity.profiles.any()) {
			this.activity.profilePage.showFirstProfile();
		}
	}

	private void addProfile(final FrameLayout parent) {
		final LauncherBoard b = this.activity.board;
		final LinearLayout chip = new LinearLayout(this.activity);
		chip.setOrientation(LinearLayout.HORIZONTAL);
		chip.setGravity(Gravity.CENTER_VERTICAL);
		final ImageView portrait = new ImageView(this.activity);
		portrait.setScaleType(ImageView.ScaleType.FIT_XY);
		final String profile = this.activity.profiles.current();
		portrait.setImageBitmap(this.activity.profilePage.portraitBitmap(this.activity.profiles.portrait(profile)));
		chip.addView(portrait, new LinearLayout.LayoutParams(px(b.chipH), px(b.chipH)));
		final TextView name = text(this.activity.profiles.any() ? profile : glue("PLAYER"), b.name,
				this.activity.art.text());
		final LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		nameParams.leftMargin = px(b.tablet ? 28 : 18);
		chip.addView(name, nameParams);
		final float right = b.tablet ? b.width - 40 : b.logoX - 20;
		onTap(chip, false, v -> this.activity.profilePage.showProfile(null));
		chip.setContentDescription(profile);
		place(parent, chip, b.chipX, b.chipY, Math.min(b.tablet ? 1400 : 900, right - b.chipX), b.chipH);
	}

	/** The tablet footer: which game art the data holds, the music box and the versions. */
	private void addFooter(final FrameLayout parent) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setBackgroundColor(Color.argb(0x8C, 0, 0, 0));
		row.setPadding(px(20), 0, px(12), 0);
		row.addView(indicator(getString(R.string.launcher_classic), true));
		final View gap = new View(this.activity);
		row.addView(gap, new LinearLayout.LayoutParams(px(18), 1));
		row.addView(indicator(getString(R.string.launcher_reforged), SkinCache.hasReforged(this.activity)));
		onTap(row, false, v -> this.activity.optionsPage.showOptions(OptionsPage.TAB_GAME_DATA));
		row.addView(new View(this.activity), new LinearLayout.LayoutParams(0, 1, 1));
		final LinearLayout music = new LinearLayout(this.activity);
		music.setGravity(Gravity.CENTER_VERTICAL);
		music.addView(text(getString(R.string.launcher_music), 28, Color.rgb(0xE6, 0xE0, 0xD2)));
		final LauncherKit.CheckDrawable check = new LauncherKit.CheckDrawable(this.activity.art);
		check.setChecked(this.activity.preferences.getBoolean(KEY_MUSIC, true));
		final View box = new View(this.activity);
		box.setBackground(check);
		final LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(px(52), px(52));
		boxParams.leftMargin = px(12);
		music.addView(box, boxParams);
		music.setMinimumHeight(px(88));
		onTap(music, false, v -> {
			final boolean on = !this.activity.preferences.getBoolean(KEY_MUSIC, true);
			this.activity.preferences.edit().putBoolean(KEY_MUSIC, on).apply();
			check.setChecked(on);
			this.activity.updateMusic();
		});
		row.addView(music);
		place(parent, row, 24, 1600, 592, 88);

		final TextView version = text(buildLine() + dataVersion(), 24, LauncherKit.CAPTION);
		version.setPadding(px(20), 0, 0, 0);
		version.setShadowLayer(0, 0, 0, 0);
		place(parent, version, 24, showsBuildBadge() ? 1766 : 1730, 592, 48);
	}

	private View indicator(final String label, final boolean present) {
		final LinearLayout item = new LinearLayout(this.activity);
		item.setGravity(Gravity.CENTER_VERTICAL);
		final GradientDrawable dot = new GradientDrawable();
		dot.setShape(GradientDrawable.OVAL);
		dot.setColor(present ? LauncherKit.OK : LauncherKit.OFF);
		final View mark = new View(this.activity);
		mark.setBackground(dot);
		final LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(px(20), px(20));
		markParams.rightMargin = px(10);
		item.addView(mark, markParams);
		item.addView(text(label, 28, Color.rgb(0xE6, 0xE0, 0xD2)));
		// The dot's colour alone says nothing to a screen reader; the word does.
		item.setContentDescription(
				label + ": " + getString(present ? R.string.options_found : R.string.options_missing));
		return item;
	}

	/** Such as "v0.3.12 (abc1234)", with a marker when the build is not an official one. */
	String buildLine() {
		final String origin = WarsmashApplication.originLabel(this.activity);
		if (!origin.isEmpty()) {
			return BuildInfo.current().displayVersion() + " - " + BuildOrigin.text(origin);
		}
		return BuildInfo.current().displayVersion()
				+ (BuildInfo.current().isOfficial() ? "" : " - " + getString(R.string.build_unofficial));
	}

	private boolean showsBuildBadge() {
		final String origin = WarsmashApplication.originLabel(this.activity);
		return !origin.isEmpty() && !BuildOrigin.DEBUG.equals(origin);
	}

	/**
	 * A small label on Home for a build that is not signed with the project's key; the About page says it too. A debug
	 * build is named in the version line already, so the label would only say it twice.
	 */
	private static final float BADGE_W = 380;

	private void addBuildBadge(final FrameLayout parent) {
		if (!showsBuildBadge()) {
			return;
		}
		final String origin = WarsmashApplication.originLabel(this.activity);
		final LauncherBoard b = this.activity.board;
		final String notice = BuildOrigin.notice(origin);
		final TextView badge = text(notice, b.tablet ? 24 : 18, LauncherKit.GOLD);
		badge.setSingleLine(false);
		badge.setMaxLines(2);
		onTap(badge, false, v -> {
			try {
				this.activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ProjectLink.url())));
			}
			catch (final RuntimeException e) {
				// No browser on the device; the address stays readable on Home.
			}
		});
		if (b.tablet) {
			place(parent, badge, 48, 1694, 560, 68);
		}
		else {
			// Under the logo, which is the top corner nothing else of Home's phone layout uses; the address needs more
			// than the logo's width.
			badge.setGravity(Gravity.END);
			final float left = b.logoX + b.logoW - BADGE_W;
			place(parent, badge, left, b.logoY + b.logoH - 6, (b.logoX + b.logoW) - left, 52);
		}
	}

	String versionName() {
		try {
			return this.activity.getPackageManager().getPackageInfo(this.activity.getPackageName(), 0).versionName;
		}
		catch (final PackageManager.NameNotFoundException e) {
			return "";
		}
	}

	boolean installedGame() {
		return "CASC".equalsIgnoreCase(this.activity.ini.get("DataSources").getField("Type00"));
	}

	String dataFolder() {
		return this.activity.ini.get("DataSources").getField("Path00").replace("\"", "");
	}

	/**
	 * The version and build of the game the data comes from: an installed game's build info; for a folder, the build
	 * info or the data packer's note it was made with, else that the data does not say.
	 */
	String dataVersion() {
		final File folder = new File(dataFolder());
		String version = "";
		if (installedGame()) {
			version = DataFolderCheck.describe(DataFolderCheck.Kind.CASC, folder).replace("version ", "");
		}
		else {
			version = DataFolderCheck.folderGameVersion(folder);
		}
		return " (" + (version.isEmpty() ? getString(R.string.launcher_data_version_unknown) : version) + ")";
	}
}
