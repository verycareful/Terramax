// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.datafix.DataFixesManager;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** A world without a server: the game's own blocks, light and chunks, in chunks put there by hand. */
final class LooseWorld extends World {
	private static final long SEED = 1L;

	private final Map<ChunkPos, Chunk> chunks = new HashMap<>();
	private final Chunk missing;

	LooseWorld(WorldType type) {
		super(null, new WorldInfo(new WorldSettings(SEED, GameType.CREATIVE, false, false, type), "loose"),
				new WorldProviderSurface(), new Profiler(), false);
		provider.setDimension(0);
		provider.setWorld(this);
		missing = new EmptyChunk(this, 0, 0);
		chunkProvider = createChunkProvider();
	}

	/** Has to come before any world: it registers the game's blocks. */
	static void startGame() {
		ModMetadata mod = new ModMetadata();
		mod.modId = "terramax";
		Bootstrap.register();
		Loader.instance().setupTestHarness(new DummyModContainer(mod));

		// Forge asks its client or server side for what brings old saves up to date. There is neither.
		Object fixer = DataFixesManager.createFixer();
		Object side = Proxy.newProxyInstance(LooseWorld.class.getClassLoader(), new Class<?>[] {IFMLSidedHandler.class},
				(proxy, method, arguments) -> method.getReturnType().isInstance(fixer) ? fixer : null);
		ReflectionHelper.setPrivateValue(FMLCommonHandler.class, FMLCommonHandler.instance(), side, "sidedDelegate");
	}

	void put(Chunk chunk) {
		chunks.put(chunk.getPos(), chunk);
		chunk.onLoad();
	}

	Iterable<Chunk> chunks() {
		return chunks.values();
	}

	@Override
	protected IChunkProvider createChunkProvider() {
		return new IChunkProvider() {
			@Override
			public Chunk getLoadedChunk(int x, int z) {
				return chunks.get(new ChunkPos(x, z));
			}

			@Override
			public Chunk provideChunk(int x, int z) {
				Chunk chunk = getLoadedChunk(x, z);
				return chunk == null ? missing : chunk;
			}

			@Override
			public boolean tick() {
				return false;
			}

			@Override
			public String makeString() {
				return "loose";
			}

			@Override
			public boolean isChunkGeneratedAt(int x, int z) {
				return getLoadedChunk(x, z) != null;
			}
		};
	}

	/** There is no save whose lock could be checked. */
	@Override
	public void checkSessionLock() {
	}

	@Override
	protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
		return chunks.containsKey(new ChunkPos(x, z));
	}
}
