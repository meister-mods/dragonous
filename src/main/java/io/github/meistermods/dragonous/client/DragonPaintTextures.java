package io.github.meistermods.dragonous.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonMorph;
import io.github.meistermods.dragonous.entity.DragonPart;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FastColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Composes the three coat palettes and the fixed horn palette for each visible appearance. */
@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DragonPaintTextures {
  private record Key(DragonSpecies species, DragonAppearance appearance) {}

  private static final class Cached {
    final ResourceLocation location;
    long lastFrame;

    Cached(ResourceLocation location) {
      this.location = location;
    }
  }

  private static final int CACHE_SIZE = 16;
  private static final int PIGMENTS = 15;
  private static final int IVORY_MASK_SLOT = 3;
  private static final int MARKING_INK = 5;
  private static final int MARKING_RIM = 6;
  private static final int IRIS = 12;
  // Interpolate the two sRGB pigments in linear light, without per-texel exponentiation.
  private static final int[] TO_LINEAR = new int[256];
  private static final int[] TO_SRGB = new int[4096];

  static {
    int maxLinear = TO_SRGB.length - 1;
    for (int i = 0; i < TO_LINEAR.length; i++) {
      double srgb = i / 255.0;
      double linear = srgb <= 0.04045 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
      TO_LINEAR[i] = (int) Math.round(linear * maxLinear);
    }
    for (int i = 0; i < TO_SRGB.length; i++) {
      double linear = (double) i / maxLinear;
      double srgb =
          linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
      TO_SRGB[i] = (int) Math.round(srgb * 255);
    }
  }

  private static final Map<Key, Cached> textures = new LinkedHashMap<>(32, 0.75F, true);
  private static final Map<ResourceLocation, NativeImage> masks = new HashMap<>();
  // Reuse the locations too: Minecraft memoizes render types by texture location.
  private static final ArrayDeque<ResourceLocation> freeLocations = new ArrayDeque<>();
  private static Map<String, int[]> palettes = Map.of();
  private static long frame;
  private static int nextLocation;

  public static ResourceLocation texture(DragonSpecies species, DragonAppearance appearance) {
    Cached cached =
        textures.computeIfAbsent(new Key(species, appearance), DragonPaintTextures::compose);
    cached.lastFrame = frame;
    return cached.location;
  }

  private static int[] pigments(String paletteId) {
    if (palettes.isEmpty()) palettes = readPalettes(Minecraft.getInstance().getResourceManager());
    int[] colors = palettes.get(paletteId);
    if (colors == null) throw new IllegalStateException("Missing dragon palette " + paletteId);
    return colors;
  }

  private static Cached compose(Key key) {
    Minecraft client = Minecraft.getInstance();
    ResourceManager resources = client.getResourceManager();
    ResourceLocation maskId =
        id(
            "dragon_frames/"
                + key.species.frameName
                + "/"
                + key.appearance.pattern().id()
                + "_paint.png");
    NativeImage mask = masks.computeIfAbsent(maskId, location -> readMask(resources, location));

    // Red and green each select a part and pigment; blue is the weight of the second pigment.
    int[] lookup = new int[256];
    Arrays.fill(lookup, 0xFFFF00FF);
    var morph = key.appearance.morph();
    for (DragonPart part : DragonPart.values()) {
      String palette =
          switch (morph) {
            case ALBINO, MELANISTIC -> morph.id();
            default -> key.appearance.palette(part).id();
          };
      System.arraycopy(pigments(palette), 0, lookup, part.ordinal() << 4, PIGMENTS);
    }
    if (morph == DragonMorph.STAR_EYED) lookup[IRIS] = FastColor.ABGR32.color(255, 246, 243, 69);
    System.arraycopy(pigments("ivory"), 0, lookup, IVORY_MASK_SLOT << 4, PIGMENTS);
    int markingOffset = DragonPart.MARKINGS.ordinal() << 4;
    NativeImage painted =
        mask.mappedCopy(
            pixel -> {
              int coat =
                  blendPigments(
                      lookup[FastColor.ABGR32.red(pixel)],
                      lookup[FastColor.ABGR32.green(pixel)],
                      FastColor.ABGR32.blue(pixel));
              // Alpha encodes the marking pigment and its coverage. Legacy RGB masks read as 255.
              int overlay = FastColor.ABGR32.alpha(pixel);
              int coverage = 127 - (overlay & 127);
              if (coverage == 0) return coat;
              int pigment = lookup[markingOffset + (overlay < 128 ? MARKING_INK : MARKING_RIM)];
              return blendPigments(coat, pigment, (coverage * 255 + 63) / 127);
            });
    ResourceLocation location =
        freeLocations.isEmpty()
            ? id("generated/dragon_paint/" + nextLocation++)
            : freeLocations.removeFirst();
    client.getTextureManager().register(location, new DynamicTexture(painted));
    return new Cached(location);
  }

  private static int blendPigments(int first, int second, int weight) {
    if (first == second || weight == 0) return first;
    if (weight == 255) return second;
    return FastColor.ABGR32.color(
        255,
        blendChannel(FastColor.ABGR32.blue(first), FastColor.ABGR32.blue(second), weight),
        blendChannel(FastColor.ABGR32.green(first), FastColor.ABGR32.green(second), weight),
        blendChannel(FastColor.ABGR32.red(first), FastColor.ABGR32.red(second), weight));
  }

  private static int blendChannel(int first, int second, int weight) {
    int linear = (TO_LINEAR[first] * (255 - weight) + TO_LINEAR[second] * weight + 127) / 255;
    return TO_SRGB[linear];
  }

  private static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, path);
  }

  private static NativeImage readMask(ResourceManager resources, ResourceLocation location) {
    try (var input = resources.open(location)) {
      return NativeImage.read(NativeImage.Format.RGBA, input);
    } catch (IOException e) {
      throw new IllegalStateException("Unable to read dragon paint mask " + location, e);
    }
  }

  private static Map<String, int[]> readPalettes(ResourceManager resources) {
    Map<String, int[]> result = new HashMap<>();
    try (var reader = resources.openAsReader(id("dragon_frames/palettes.json"))) {
      var table = JsonParser.parseReader(reader).getAsJsonObject();
      for (var entry : table.entrySet()) {
        var colors = entry.getValue().getAsJsonArray();
        if (colors.size() != PIGMENTS) {
          throw new IllegalArgumentException(
              "Expected " + PIGMENTS + " pigments for " + entry.getKey());
        }
        int[] pigments = new int[PIGMENTS];
        for (int i = 0; i < PIGMENTS; i++) {
          String hex = colors.get(i).getAsString();
          if (!hex.matches("#[0-9a-fA-F]{6}"))
            throw new IllegalArgumentException("Invalid pigment " + hex);
          int rgb = Integer.parseInt(hex.substring(1), 16);
          pigments[i] = FastColor.ABGR32.color(255, rgb & 255, (rgb >> 8) & 255, rgb >> 16);
        }
        result.put(entry.getKey(), pigments);
      }
    } catch (IOException | RuntimeException e) {
      throw new IllegalStateException("Unable to read dragon_frames/palettes.json", e);
    }
    return result;
  }

  @SubscribeEvent
  public static void registerReload(RegisterClientReloadListenersEvent event) {
    event.registerReloadListener(
        (ResourceManagerReloadListener)
            resources -> {
              var manager = Minecraft.getInstance().getTextureManager();
              textures.values().forEach(cached -> manager.release(cached.location));
              textures.clear();
              masks.values().forEach(NativeImage::close);
              masks.clear();
              palettes = Map.of();
              freeLocations.clear();
              nextLocation = 0;
            });
  }

  @Mod.EventBusSubscriber(modid = Dragonous.MOD_ID, value = Dist.CLIENT)
  public static final class FrameCleanup {
    @SubscribeEvent
    public static void afterRender(TickEvent.RenderTickEvent event) {
      if (event.phase != TickEvent.Phase.END) return;
      // Keep every texture used by this frame, even when a herd exceeds the idle-cache budget.
      var oldest = textures.values().iterator();
      while (textures.size() > CACHE_SIZE && oldest.hasNext()) {
        Cached cached = oldest.next();
        if (cached.lastFrame == frame) break;
        Minecraft.getInstance().getTextureManager().release(cached.location);
        freeLocations.addLast(cached.location);
        oldest.remove();
      }
      frame++;
    }
  }

  private DragonPaintTextures() {}
}
