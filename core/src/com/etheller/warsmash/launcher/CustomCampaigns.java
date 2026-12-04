package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.units.DataTable;

/**
 * The custom campaigns (.w3n) of the player's content folder: they are kept in its Campaigns folder, listed on the
 * campaign pages and imported there from a picked file.
 */
public final class CustomCampaigns {
	/** Where the content folder keeps its campaigns. */
	public static final String FOLDER = "Campaigns";
	private static final int MAX_NAME = 120;

	private CustomCampaigns() {
	}

	/** The campaigns of a content folder, by file name; none without a folder. */
	public static List<File> list(final File root) {
		final List<File> campaigns = new ArrayList<>();
		final File[] files = root == null ? null : new File(root, FOLDER).listFiles();
		if (files != null) {
			for (final File file : files) {
				if (file.isFile() && War3Campaign.isCampaignFile(file.getName())) {
					campaigns.add(file);
				}
			}
		}
		Collections.sort(campaigns,
				(a, b) -> a.getName().toLowerCase(Locale.ROOT).compareTo(b.getName().toLowerCase(Locale.ROOT)));
		return campaigns;
	}

	/**
	 * The file of a campaign a save or a launch names: the file itself while it is there, else the campaign of the same
	 * name in the content folder the configuration names (a folder moved or chosen again keeps its campaigns).
	 *
	 * @return null when neither is found
	 */
	public static File find(final DataTable ini, final String path) {
		if ((path == null) || path.isEmpty()) {
			return null;
		}
		final File named = MapFiles.find(path);
		if ((named != null) && named.isFile()) {
			return named;
		}
		final File root = CustomContent.folder(ini);
		if (root != null) {
			final File kept = new File(new File(root, FOLDER), new File(path.replace('\\', '/')).getName());
			if (kept.isFile()) {
				return kept;
			}
		}
		return null;
	}

	/** The file name a picked campaign is kept under: its name without folders, or null when it is not a .w3n. */
	public static String campaignFileName(final String displayName) {
		if (displayName == null) {
			return null;
		}
		String name = displayName.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1);
		final StringBuilder clean = new StringBuilder();
		for (int i = 0; i < name.length(); i++) {
			final char c = name.charAt(i);
			clean.append((c < ' ') || ("<>:\"|?*".indexOf(c) >= 0) ? '_' : c);
		}
		name = clean.toString().trim();
		if (((name.length() - War3Campaign.EXTENSION.length()) < 1) || (name.length() > MAX_NAME)
				|| !War3Campaign.isCampaignFile(name) || name.startsWith(".")) {
			return null;
		}
		return name;
	}

	/**
	 * Copies a campaign into the content folder's Campaigns folder after checking it can be read as one; a file that
	 * fails the check is not kept. A campaign of the same name is replaced.
	 *
	 * @param displayName the name of the picked file
	 * @return the campaign's file in the folder
	 */
	public static File importCampaign(final File root, final String displayName, final InputStream in)
			throws CustomContent.ImportException {
		final String name = campaignFileName(displayName);
		if (name == null) {
			throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
		}
		if (!CustomContent.ensureStructure(root)) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_FOLDER, null);
		}
		final File folder = new File(root, FOLDER);
		// Not named like a campaign until it is checked, so that a list made meanwhile never offers half a file.
		final File partial = new File(folder, name + ".part");
		try {
			Files.copy(in, partial.toPath(), StandardCopyOption.REPLACE_EXISTING);
			check(partial);
			final File campaign = new File(folder, name);
			Files.move(partial.toPath(), campaign.toPath(), StandardCopyOption.REPLACE_EXISTING);
			return campaign;
		}
		catch (final CustomContent.ImportException e) {
			partial.delete();
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			partial.delete();
			throw new CustomContent.ImportException(CustomContent.Problem.IO, e);
		}
	}

	/** Opens the file as the campaign pages would: its information and at least one mission. */
	static void check(final File file) throws CustomContent.ImportException {
		try (War3Campaign campaign = War3Campaign.open(file)) {
			if (campaign.getInfo().getButtons().isEmpty()) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_INFORMATION, null);
			}
		}
		catch (final CustomContent.ImportException e) {
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, e);
		}
	}

	/** Whether a picked file is to be imported as a campaign rather than as a map. */
	public static boolean isCampaignName(final String displayName) {
		return campaignFileName(displayName) != null;
	}
}
