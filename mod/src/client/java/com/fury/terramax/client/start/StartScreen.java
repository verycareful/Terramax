// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.start;

import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.StartClimate;
import com.fury.terramax.core.world.StartLand;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import java.util.function.Consumer;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Asks where to start in a new world: in which climate, and on what kind of land. */
public final class StartScreen extends Screen {
	private static final int BUTTON_WIDTH = 240;
	private static final int BUTTON_HEIGHT = 20;
	private static final int TEXT_WIDTH = 300;
	private static final int SPACING = 8;

	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
	private final Screen parent;
	private final Consumer<StartChoice> chosen;
	private StartClimate climate;
	private StartLand land;

	private StartScreen(final Screen parent, final StartChoice current, final Consumer<StartChoice> chosen) {
		super(Component.translatable("terramax.start.title"));
		this.parent = parent;
		this.chosen = chosen;
		this.climate = current.climate();
		this.land = current.land();
	}

	/** The screen behind the Customize button of Terramax's world type. */
	public static Screen of(final CreateWorldScreen parent, final WorldCreationContext settings) {
		StartChoice current = settings.selectedDimensions().overworld().getBiomeSource()
				instanceof TerramaxBiomeSource source ? source.start() : StartChoice.DEFAULT;

		return new StartScreen(parent, current, choice -> parent.getUiState().updateDimensions(
				(registries, dimensions) -> dimensions.replaceOverworldGenerator(
						registries, startingAt(dimensions.overworld(), choice))));
	}

	private static ChunkGenerator startingAt(final ChunkGenerator generator, final StartChoice choice) {
		return generator instanceof NoiseBasedChunkGenerator noise
				&& noise.getBiomeSource() instanceof TerramaxBiomeSource source
				? new NoiseBasedChunkGenerator(source.startingAt(choice), noise.generatorSettings())
				: generator;
	}

	@Override
	protected void init() {
		layout.addTitleHeader(title, font);

		LinearLayout contents = layout.addToContents(LinearLayout.vertical().spacing(SPACING));
		contents.defaultCellSetting().alignHorizontallyCenter();
		// Above the buttons, whose tooltips open downward.
		contents.addChild(new MultiLineTextWidget(Component.translatable("terramax.start.about"), font)
				.setMaxWidth(TEXT_WIDTH).setCentered(true));
		contents.addChild(CycleButton.<StartClimate>builder(StartNames::of, climate)
				.withValues(StartClimate.values())
				.withTooltip(value -> Tooltip.create(StartNames.about(value)))
				.create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable("terramax.start.climate"),
						(button, value) -> climate = value));
		contents.addChild(CycleButton.<StartLand>builder(StartNames::of, land)
				.withValues(StartLand.values())
				.withTooltip(value -> Tooltip.create(StartNames.about(value)))
				.create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable("terramax.start.land"),
						(button, value) -> land = value));

		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(SPACING));
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> {
			chosen.accept(new StartChoice(climate, land));
			onClose();
		}).build());
		footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).build());

		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
