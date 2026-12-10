package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class DragonAnimation {
  private static final String[] NECK = {"neck_01", "neck_02", "neck_03", "neck_04", "neck_05"};
  private static final String[] TAIL = {
    "tail_01", "tail_02", "tail_03", "tail_04", "tail_05",
    "tail_06", "tail_07", "tail_08", "tail_09", "tail_10"
  };

  private DragonAnimation() {}

  static void pose(
      DragonFrame frame,
      DragonAnimal animal,
      float limbSwing,
      float limbSwingAmount,
      float ageInTicks,
      float netHeadYaw,
      float headPitch) {
    Map<String, ModelPart> bones = frame.bones();
    bones.values().forEach(ModelPart::resetPose);

    DragonSpecies species = animal.getSpecies();
    ModelPart body = bones.get("body");
    float time = ageInTicks + (animal.getId() * 7 & 63);
    float movement = Mth.clamp(limbSwingAmount * 2.0F, 0.0F, 1.0F);
    // The source frames have different proportions. Use their actual hip height for the stride.
    float height = Math.abs(body.y);
    float stride = limbSwing * Mth.clamp(25.0F / height, 0.85F, 3.6F);
    boolean flying = species == DragonSpecies.SKY_DRAGON;
    if (flying) {
      fly(bones, body, height, time, movement);
    } else {
      walk(bones, species, body, height, time, stride, movement);
    }

    float yaw = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
    float pitch = Mth.clamp(headPitch, -35.0F, 35.0F) * Mth.DEG_TO_RAD;
    int neckCount =
        switch (species) {
          case DRAGON -> 4;
          case DRAKE -> 1;
          case SKY_DRAGON -> 5;
          case WYVERN -> 2;
        };
    for (int i = 0; i < neckCount; i++) {
      ModelPart joint = bones.get(NECK[i]);
      joint.yRot = yaw * 0.5F / neckCount;
      joint.xRot = (pitch * 0.5F + 0.035F * Mth.sin(time * 0.10F - i * 0.4F)) / neckCount;
    }
    ModelPart head = bones.get("head");
    head.yRot = yaw * 0.5F;
    head.xRot = pitch * 0.5F;

    for (int i = 0; i < TAIL.length; i++) {
      ModelPart joint = bones.get(TAIL[i]);
      if (joint == null) break;
      float idleWave = Mth.sin(time * (flying ? 0.14F : 0.075F) - i * 0.55F);
      joint.yRot = (flying ? 0.073F : 0.037F) * idleWave;
      if (flying) {
        joint.xRot = 0.035F * Mth.sin(time * 0.14F - i * 0.55F - 1.3F);
      } else {
        joint.yRot += 0.045F * movement * Mth.sin(stride - i * 0.45F);
      }
    }
  }

  private static void walk(
      Map<String, ModelPart> bones,
      DragonSpecies species,
      ModelPart body,
      float height,
      float time,
      float stride,
      float movement) {
    float bob =
        height
            * (0.009F * Mth.sin(time * 0.10F)
                + 0.022F * movement * (1.0F + Mth.cos(2.0F * stride)));
    float travel = height * 0.225F * movement;
    body.y += bob;
    boolean wyvern = species == DragonSpecies.WYVERN;
    String shinL = wyvern ? "hind_shank_l" : "hind_shin_l";
    String shinR = wyvern ? "hind_shank_r" : "hind_shin_r";
    step(
        bones.get("hind_leg_l"),
        bones.get(shinL),
        bones.get("hind_foot_l"),
        stride,
        travel,
        movement,
        bob);
    step(
        bones.get("hind_leg_r"),
        bones.get(shinR),
        bones.get("hind_foot_r"),
        stride + Mth.PI,
        travel,
        movement,
        bob);
    if (!wyvern) {
      // Diagonally opposite feet advance together, with a small foreleg lead.
      step(
          bones.get("fore_leg_l"),
          bones.get("fore_shin_l"),
          bones.get("fore_foot_l"),
          stride + Mth.PI + 0.28F,
          travel,
          movement,
          bob);
      step(
          bones.get("fore_leg_r"),
          bones.get("fore_shin_r"),
          bones.get("fore_foot_r"),
          stride + 0.28F,
          travel,
          movement,
          bob);
    }
    if (species != DragonSpecies.DRAKE) {
      float settle = 0.018F * Mth.sin(time * 0.11F);
      float balance = 0.045F * movement * Mth.sin(stride);
      ModelPart left = bones.get("wing_l");
      ModelPart right = bones.get("wing_r");
      left.zRot = Math.signum(left.x) * settle;
      right.zRot = Math.signum(right.x) * settle;
      left.xRot = balance;
      right.xRot = -balance;
    }
  }

  // Solve the two leg segments in their sagittal plane. The foot stays level and returns
  // to the bind-pose ground height during stance, including while the torso bobs.
  private static void step(
      ModelPart thigh,
      ModelPart shin,
      ModelPart foot,
      float phase,
      float travel,
      float movement,
      float bob) {
    float thighLength = Mth.sqrt(shin.y * shin.y + shin.z * shin.z);
    float shinLength = Mth.sqrt(foot.y * foot.y + foot.z * foot.z);
    float restHeight = shin.y + foot.y;
    float swing = Math.max(0.0F, -Mth.cos(phase));
    float y = restHeight - bob - restHeight * 0.22F * movement * swing * swing;
    float z = (shin.z + foot.z) * (1.0F - 0.4F * movement) + travel * Mth.sin(phase);

    float upperRest = (float) Math.atan2(shin.z, shin.y);
    float kneeRest = (float) Math.atan2(foot.z, foot.y) - upperRest;
    float kneeCos =
        (y * y + z * z - thighLength * thighLength - shinLength * shinLength)
            / (2.0F * thighLength * shinLength);
    float knee = Math.copySign((float) Math.acos(Mth.clamp(kneeCos, -1.0F, 1.0F)), kneeRest);
    float upper =
        (float)
            (Math.atan2(z, y)
                - Math.atan2(shinLength * Mth.sin(knee), thighLength + shinLength * Mth.cos(knee)));
    thigh.xRot = upper - upperRest;
    shin.xRot = knee - kneeRest;
    foot.xRot = -(thigh.xRot + shin.xRot);
  }

  private static void fly(
      Map<String, ModelPart> bones, ModelPart body, float height, float time, float movement) {
    float beat = time * 0.27F;
    body.y += height * 0.07F * Mth.sin(beat - 0.8F);
    body.xRot = 0.035F * Mth.sin(beat - 0.5F);
    bones.get("body_02").yRot = 0.06F * Mth.sin(time * 0.14F + 0.9F);
    bones.get("body_03").yRot = 0.07F * Mth.sin(time * 0.14F + 0.45F);
    float amplitude = 0.39F + movement * 0.14F;
    flap(
        bones.get("wing_l"),
        bones.get("wing_forearm_l"),
        bones.get("wing_hand_l"),
        beat,
        amplitude);
    flap(
        bones.get("wing_r"),
        bones.get("wing_forearm_r"),
        bones.get("wing_hand_r"),
        beat,
        amplitude);
  }

  private static void flap(
      ModelPart shoulder, ModelPart forearm, ModelPart hand, float beat, float amplitude) {
    float side = Math.signum(shoulder.x);
    shoulder.zRot = side * amplitude * Mth.sin(beat);
    forearm.zRot = side * 0.19F * Mth.sin(beat - 0.65F);
    hand.zRot = side * 0.13F * Mth.sin(beat - 1.0F);
  }
}
