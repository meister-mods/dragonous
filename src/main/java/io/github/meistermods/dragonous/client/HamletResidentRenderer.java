package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModResidents;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class HamletResidentRenderer
    extends HumanoidMobRenderer<HamletResident, PlayerModel<HamletResident>> {
  private static final ResourceLocation[] WORKERS = skins("worker");
  private static final ResourceLocation[] FARMERS = skins("farmer");
  private static final ResourceLocation[] BAKERS = skins("baker");
  private static final ResourceLocation[] WEAVERS = skins("weaver");
  private static final ResourceLocation[] SHEPHERDS = skins("shepherd");
  private static final ResourceLocation[] HUNTERS = skins("hunter");
  private static final ResourceLocation[] MASONS = skins("mason");
  private static final ResourceLocation[] CARTOGRAPHERS = skins("cartographer");
  private static final ResourceLocation[] APOTHECARIES = skins("apothecary");

  private HamletResidentRenderer(EntityRendererProvider.Context context) {
    super(context, new ResidentModel(context.bakeLayer(ModelLayers.PLAYER)), 0.45F);
  }

  @SubscribeEvent
  public static void register(EntityRenderersEvent.RegisterRenderers event) {
    event.registerEntityRenderer(ModResidents.RESIDENT.get(), HamletResidentRenderer::new);
    event.registerEntityRenderer(ModResidents.HUNTER.get(), HamletResidentRenderer::new);
  }

  @Override
  public ResourceLocation getTextureLocation(HamletResident resident) {
    ResourceLocation[] wardrobe =
        resident.isBaby()
            ? WORKERS
            : switch (resident.occupation()) {
              case HUNTER -> HUNTERS;
              case MASON -> MASONS;
              case CARTOGRAPHER -> CARTOGRAPHERS;
              case APOTHECARY -> APOTHECARIES;
              case FARMER -> FARMERS;
              case BAKER -> BAKERS;
              case WEAVER -> WEAVERS;
              case SHEPHERD -> SHEPHERDS;
            };
    return wardrobe[Math.floorMod(resident.getUUID().hashCode(), wardrobe.length)];
  }

  private static ResourceLocation[] skins(String wardrobe) {
    ResourceLocation[] skins = new ResourceLocation[4];
    for (int i = 0; i < skins.length; i++) {
      skins[i] =
          ResourceLocation.fromNamespaceAndPath(
              Dragonous.MOD_ID, "textures/entity/hamlet/" + wardrobe + "_" + i + ".png");
    }
    return skins;
  }

  private static final class ResidentModel extends PlayerModel<HamletResident> {
    ResidentModel(ModelPart root) {
      super(root, false);
    }

    @Override
    public void setupAnim(
        HamletResident resident, float step, float stride, float age, float yaw, float pitch) {
      ArmPose main = resident.getMainHandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
      ArmPose off = resident.getOffhandItem().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
      if (resident.isUsingItem() && resident.getUseItem().getUseAnimation() == UseAnim.BOW) {
        if (resident.getUsedItemHand() == InteractionHand.MAIN_HAND) main = ArmPose.BOW_AND_ARROW;
        else off = ArmPose.BOW_AND_ARROW;
      }
      boolean rightHanded = resident.getMainArm() == HumanoidArm.RIGHT;
      rightArmPose = rightHanded ? main : off;
      leftArmPose = rightHanded ? off : main;
      super.setupAnim(resident, step, stride, age, yaw, pitch);
    }
  }
}
