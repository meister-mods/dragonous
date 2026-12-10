package io.github.meistermods.dragonous.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.meistermods.dragonous.Dragonous;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A growth-stage model with independently poseable joints and the original per-face UVs. */
public record DragonFrame(ModelPart root, Map<String, ModelPart> bones) {
  private static final Gson GSON = new Gson();

  public static DragonFrame load(ResourceManager resources, String species, int stage) {
    var id =
        ResourceLocation.fromNamespaceAndPath(
            Dragonous.MOD_ID, "dragon_frames/" + species + "/s" + stage + ".glb");
    try (var input = resources.open(id)) {
      ByteBuffer file = ByteBuffer.wrap(input.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
      if (file.getInt() != 0x46546c67 || file.getInt() != 2 || file.getInt() != file.capacity()) {
        throw new IllegalArgumentException("Invalid GLB 2 header");
      }
      ByteBuffer json = chunk(file, 0x4e4f534a);
      Document document =
          GSON.fromJson(StandardCharsets.UTF_8.decode(json).toString(), Document.class);
      ByteBuffer vertices = chunk(file, 0x004e4942);
      Map<String, ModelPart> bones = new LinkedHashMap<>();
      int rootIndex = document.scenes[document.scene].nodes[0];
      ModelPart root = document.bakeJoint(rootIndex, vertices, bones, true);
      return new DragonFrame(root, Map.copyOf(bones));
    } catch (IOException | RuntimeException e) {
      throw new IllegalStateException("Unable to bake dragon frame " + id, e);
    }
  }

  private static ByteBuffer chunk(ByteBuffer file, int type) {
    int length = file.getInt();
    if (file.getInt() != type) throw new IllegalArgumentException("Unexpected GLB chunk");
    ByteBuffer contents = file.slice(file.position(), length).order(ByteOrder.LITTLE_ENDIAN);
    file.position(file.position() + length);
    return contents;
  }

  // The supplied GLBs contain rigid cuboids attached to translated joint nodes.
  // Mesh transforms are baked once; only the joint ModelParts need to move at render time.
  private record Scene(int[] nodes) {}

  private record Node(
      String name,
      float[] translation,
      float[] rotation,
      float[] scale,
      Integer mesh,
      int[] children) {}

  private record Mesh(Primitive[] primitives) {}

  private record Primitive(Map<String, Integer> attributes, int indices, int material) {}

  private record Material(String name) {}

  private record Accessor(int bufferView, int byteOffset, int componentType, int count) {}

  private record View(int byteOffset, int byteLength, int byteStride) {}

  private record Document(
      int scene,
      Scene[] scenes,
      Node[] nodes,
      Mesh[] meshes,
      Material[] materials,
      Accessor[] accessors,
      View[] bufferViews) {
    ModelPart bakeJoint(int index, ByteBuffer data, Map<String, ModelPart> bones, boolean isRoot) {
      Node joint = nodes[index];
      Map<String, ModelPart> children = new LinkedHashMap<>();
      List<Face> faces = new ArrayList<>();
      var seams = webEdges(joint);
      for (int childIndex : joint.children) {
        Node child = nodes[childIndex];
        if (child.mesh == null) {
          children.put(child.name, bakeJoint(childIndex, data, bones, false));
        } else {
          for (Primitive primitive : meshes[child.mesh].primitives) {
            bakeFaces(child, primitive, data, faces, seams.get(child));
          }
        }
      }
      List<ModelPart.Cube> geometry = faces.isEmpty() ? List.of() : List.of(new JointMesh(faces));
      ModelPart part = new ModelPart(geometry, children);
      Vector3f pivot = modelAxes(vector(joint.translation)).mul(16);
      part.setInitialPose(PartPose.offset(pivot.x, pivot.y + (isRoot ? 24 : 0), pivot.z));
      part.resetPose();
      bones.put(joint.name, part);
      return part;
    }

    // Each numbered fan in the source is a series of parallel rectangular strips.
    // Meet at the interpolated leading/trailing contour on BOTH sides of each shared edge.
    // Otherwise adjacent fans have staircase-shaped holes visible against the sky.
    private Map<Node, WebStrip> webEdges(Node joint) {
      Map<String, List<Node>> panels = new LinkedHashMap<>();
      for (int index : joint.children) {
        Node node = nodes[index];
        if (node.mesh == null
            || !materials[meshes[node.mesh].primitives[0].material].name.equals("membrane"))
          continue;
        int suffix = node.name.lastIndexOf(' ');
        if (suffix > 0)
          panels
              .computeIfAbsent(node.name.substring(0, suffix), key -> new ArrayList<>())
              .add(node);
      }
      Map<Node, WebStrip> edges = new LinkedHashMap<>();
      for (var panel : panels.values()) {
        if (panel.size() < 2) continue;
        panel.sort(java.util.Comparator.comparing(node -> node.name));
        Node first = panel.get(0);
        int across = first.scale[0] < first.scale[2] ? 0 : 2;
        for (int i = 0; i < panel.size(); i++) {
          Node node = panel.get(i);
          Node before = panel.get(i == 0 ? 1 : i - 1);
          Node after = panel.get(i + 1 == panel.size() ? i - 1 : i + 1);
          var rotation = rotation(node);
          var forward =
              rotation.transformInverse(vector(after.translation).sub(vector(node.translation)));
          boolean increasing = (forward.get(across) > 0) == (i + 1 < panel.size());
          edges.put(
              node,
              new WebStrip(
                  across,
                  edge(node, increasing ? before : after, rotation, across, -0.5F),
                  edge(node, increasing ? after : before, rotation, across, 0.5F)));
        }
      }
      return edges;
    }

    private static WebEdge edge(
        Node node, Node neighbor, Quaternionf rotation, int across, float side) {
      int along = 2 - across;
      var delta =
          rotation.transformInverse(vector(neighbor.translation).sub(vector(node.translation)));
      float t = side * node.scale[across] / delta.get(across);
      return new WebEdge(
          t * delta.get(along),
          t * delta.y,
          Math.max(0, node.scale[along] + t * (neighbor.scale[along] - node.scale[along])));
    }

    ByteBuffer accessor(ByteBuffer data, int index, int componentType) {
      Accessor accessor = accessors[index];
      View view = bufferViews[accessor.bufferView];
      if (accessor.componentType != componentType || view.byteStride != 0) {
        throw new IllegalArgumentException("Unexpected cuboid vertex format");
      }
      return data.slice(
              view.byteOffset + accessor.byteOffset, view.byteLength - accessor.byteOffset)
          .order(ByteOrder.LITTLE_ENDIAN);
    }

    void bakeFaces(
        Node node, Primitive primitive, ByteBuffer data, List<Face> faces, WebStrip strip) {
      ByteBuffer positions = accessor(data, primitive.attributes.get("POSITION"), 5126);
      ByteBuffer normals = accessor(data, primitive.attributes.get("NORMAL"), 5126);
      ByteBuffer uv = accessor(data, primitive.attributes.get("TEXCOORD_0"), 5126);
      ByteBuffer indices = accessor(data, primitive.indices, 5123);
      Vector3f scale = vector(node.scale);
      Vector3f translation = vector(node.translation);
      Quaternionf rotation = rotation(node);
      for (int i = 0; i < accessors[primitive.indices].count; i += 6) {
        // GLB encodes each rectangular face as two triangles: A B C, A C D.
        int a = indices.getShort() & 0xffff;
        int b = indices.getShort() & 0xffff;
        int c = indices.getShort() & 0xffff;
        if ((indices.getShort() & 0xffff) != a || (indices.getShort() & 0xffff) != c) {
          throw new IllegalArgumentException("Expected a quad made of two triangles");
        }
        int d = indices.getShort() & 0xffff;
        Vector3f normal = modelAxes(vector(normals, a).div(scale).rotate(rotation).normalize());
        Vertex[] quad = new Vertex[4];
        int corner = 0;
        for (int index : new int[] {a, b, c, d}) {
          var local = vector(positions, index);
          var scaled = new Vector3f(local).mul(scale);
          if (strip != null) strip.fit(local, scaled);
          Vector3f position = modelAxes(scaled.rotate(rotation).add(translation));
          quad[corner++] = new Vertex(position, uv.getFloat(index * 8), uv.getFloat(index * 8 + 4));
        }
        faces.add(new Face(normal, quad));
      }
    }
  }

  private record WebEdge(float center, float elevation, float length) {}

  private record WebStrip(int across, WebEdge low, WebEdge high) {
    void fit(Vector3f local, Vector3f scaled) {
      WebEdge edge = local.get(across) < 0 ? low : high;
      int along = 2 - across;
      scaled.setComponent(along, edge.center + local.get(along) * edge.length);
      scaled.y += edge.elevation;
    }
  }

  private static Quaternionf rotation(Node node) {
    if (node.rotation == null) return new Quaternionf();
    float[] r = node.rotation;
    return new Quaternionf(r[0], r[1], r[2], r[3]);
  }

  private static Vector3f vector(float[] xyz) {
    return new Vector3f(xyz[0], xyz[1], xyz[2]);
  }

  private static Vector3f vector(ByteBuffer data, int index) {
    int offset = index * 12;
    return new Vector3f(
        data.getFloat(offset), data.getFloat(offset + 4), data.getFloat(offset + 8));
  }

  // LivingEntityRenderer flips X and Y. Both the source models and Minecraft face negative Z.
  private static Vector3f modelAxes(Vector3f vector) {
    return vector.mul(-1, -1, 1);
  }

  private record Vertex(Vector3f position, float u, float v) {}

  private record Face(Vector3f normal, Vertex[] vertices) {}

  private static final class JointMesh extends ModelPart.Cube {
    private final List<Face> faces;

    JointMesh(List<Face> faces) {
      super(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 1, 1, Set.of());
      this.faces = faces;
    }

    @Override
    public void compile(
        PoseStack.Pose pose,
        VertexConsumer buffer,
        int light,
        int overlay,
        float red,
        float green,
        float blue,
        float alpha) {
      Vector3f position = new Vector3f();
      Vector3f normal = new Vector3f();
      for (Face face : faces) {
        pose.normal().transform(face.normal, normal);
        for (Vertex vertex : face.vertices) {
          pose.pose().transformPosition(vertex.position, position);
          buffer.vertex(
              position.x,
              position.y,
              position.z,
              red,
              green,
              blue,
              alpha,
              vertex.u,
              vertex.v,
              overlay,
              light,
              normal.x,
              normal.y,
              normal.z);
        }
      }
    }
  }
}
