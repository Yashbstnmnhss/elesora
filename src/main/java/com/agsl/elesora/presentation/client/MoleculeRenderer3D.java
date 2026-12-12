package com.agsl.elesora.presentation.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.Util;

import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

public final class MoleculeRenderer3D {
    private static final double[] LIGHT = normalize(0.35, 0.80, 0.55);
    private static final double CUBE_TILT_Y = 0.38;
    private static final double CUBE_TILT_Z = 0.22;

    private MoleculeRenderer3D() {
    }

    public static float autoYaw(long periodMillis) {
        return (float) ((Util.getMillis() % periodMillis) / (double) periodMillis * Math.PI * 2.0);
    }

    public static void renderAuto(GuiGraphics graphics, MoleculeGraph graph, ElementTable table,
                                  float radius, float pitch) {
        render(graphics, graph, table, radius, autoYaw(12000L), pitch);
    }

    public static void render(GuiGraphics graphics, MoleculeGraph graph, ElementTable table,
                              float radius, float yaw, float pitch) {
        if (graph.size() == 0) {
            return;
        }
        double extent = 1.0;
        for (Atom atom : graph.atoms()) {
            double size = AtomRadius.of(table.at(atom.elementIndex()));
            extent = Math.max(extent, Math.abs(atom.x()) + size);
            extent = Math.max(extent, Math.abs(atom.y()) + size);
            extent = Math.max(extent, Math.abs(atom.z()) + size);
        }
        double scale = radius / Math.max(extent + 1.5, 3.5);
        int[] colors = new int[graph.size()];
        double[] radii = new double[graph.size()];
        for (int i = 0; i < graph.size(); i++) {
            Element element = table.at(graph.atom(i).elementIndex());
            colors[i] = ElementColor.of(element);
            radii[i] = AtomRadius.of(element);
        }

        List<Face> faces = new ArrayList<>();
        for (Atom atom : graph.atoms()) {
            double size = radii[atom.index()];
            addBox(faces, atom.x(), atom.y(), atom.z(), size,
                    CUBE_TILT_Y + tiltOf(atom.index(), 0.11),
                    CUBE_TILT_Z - tiltOf(atom.index(), 0.07),
                    colors[atom.index()], yaw, pitch, scale);
        }
        for (Bond bond : graph.bonds()) {
            Atom first = graph.atom(bond.a());
            Atom second = graph.atom(bond.b());
            Element firstElement = table.at(first.elementIndex());
            Element secondElement = table.at(second.elementIndex());
            int color = ElementColor.ofBond(firstElement, secondElement, bond.order());
            int rods = Math.max(1, (int) Math.round(bond.order()));
            double spacing = 0.30;
            for (int rod = 0; rod < rods; rod++) {
                double offset = (rod - (rods - 1) / 2.0) * spacing;
                addBond(faces, first, second, 0.14, offset,
                        radii[bond.a()] * 0.92, radii[bond.b()] * 0.92,
                        color, yaw, pitch, scale);
            }
        }

        faces.sort(Comparator.comparingDouble(Face::depth));

        VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.debugQuads());
        Matrix4f matrix = graphics.pose().last().pose();
        for (Face face : faces) {
            for (double[] point : face.points()) {
                consumer.addVertex(matrix, (float) point[0], (float) point[1], 0.0F)
                        .setColor(face.color());
            }
        }
        graphics.flush();
    }

    private static double tiltOf(int index, double step) {
        return (index * step) % 0.22 - 0.11;
    }

    private static void addBox(List<Face> faces, double cx, double cy, double cz, double half,
                               double tiltY, double tiltZ, int color, float yaw, float pitch, double scale) {
        double[][] corners = new double[8][];
        for (int i = 0; i < 8; i++) {
            double sx = (i & 1) == 0 ? -1 : 1;
            double sy = (i & 2) == 0 ? -1 : 1;
            double sz = (i & 4) == 0 ? -1 : 1;
            double[] local = tilt(sx * half, sy * half, sz * half, tiltY, tiltZ);
            corners[i] = new double[]{cx + local[0], cy + local[1], cz + local[2]};
        }
        addQuad(faces, corners, new int[]{0, 2, 6, 4}, cx, cy, cz, color, yaw, pitch, scale);
        addQuad(faces, corners, new int[]{1, 5, 7, 3}, cx, cy, cz, color, yaw, pitch, scale);
        addQuad(faces, corners, new int[]{0, 4, 5, 1}, cx, cy, cz, color, yaw, pitch, scale);
        addQuad(faces, corners, new int[]{2, 3, 7, 6}, cx, cy, cz, color, yaw, pitch, scale);
        addQuad(faces, corners, new int[]{0, 1, 3, 2}, cx, cy, cz, color, yaw, pitch, scale);
        addQuad(faces, corners, new int[]{4, 6, 7, 5}, cx, cy, cz, color, yaw, pitch, scale);
    }

    private static void addQuad(List<Face> faces, double[][] corners, int[] order,
                                double cx, double cy, double cz, int color,
                                float yaw, float pitch, double scale) {
        double[] first = corners[order[0]];
        double[] second = corners[order[1]];
        double[] fourth = corners[order[3]];
        double[] normal = normalizeArr(cross(
                new double[]{second[0] - first[0], second[1] - first[1], second[2] - first[2]},
                new double[]{fourth[0] - first[0], fourth[1] - first[1], fourth[2] - first[2]}));
        double[] centroid = new double[3];
        for (int i : order) {
            centroid[0] += corners[i][0];
            centroid[1] += corners[i][1];
            centroid[2] += corners[i][2];
        }
        centroid[0] = centroid[0] / order.length - cx;
        centroid[1] = centroid[1] / order.length - cy;
        centroid[2] = centroid[2] / order.length - cz;
        if (normal[0] * centroid[0] + normal[1] * centroid[1] + normal[2] * centroid[2] < 0.0) {
            normal = negate(normal);
        }
        addFace(faces, corners, order, normal, color, yaw, pitch, scale);
    }

    private static void addBond(List<Face> faces, Atom from, Atom to, double thickness, double rodOffset,
                                double trimFrom, double trimTo,
                                int color, float yaw, float pitch, double scale) {
        double[] a = {from.x(), from.y(), from.z()};
        double[] b = {to.x(), to.y(), to.z()};
        double[] direction = normalize(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
        double length = Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
        if (length <= trimFrom + trimTo + 0.1) {
            return;
        }
        a = new double[]{a[0] + direction[0] * trimFrom, a[1] + direction[1] * trimFrom, a[2] + direction[2] * trimFrom};
        b = new double[]{b[0] - direction[0] * trimTo, b[1] - direction[1] * trimTo, b[2] - direction[2] * trimTo};
        double[] helper = Math.abs(direction[1]) < 0.9 ? new double[]{0, 1, 0} : new double[]{1, 0, 0};
        double[] side = normalizeArr(cross(direction, helper));
        if (side[0] * 0.31 + side[1] * 0.57 + side[2] * 0.76 < 0.0) {
            side = negate(side);
        }
        double[] up = cross(direction, side);
        a = new double[]{a[0] + up[0] * rodOffset, a[1] + up[1] * rodOffset, a[2] + up[2] * rodOffset};
        b = new double[]{b[0] + up[0] * rodOffset, b[1] + up[1] * rodOffset, b[2] + up[2] * rodOffset};

        double[][] corners = new double[8][];
        for (int i = 0; i < 8; i++) {
            double[] base = (i & 4) == 0 ? a : b;
            double s = (i & 1) == 0 ? -1 : 1;
            double u = (i & 2) == 0 ? -1 : 1;
            corners[i] = new double[]{
                    base[0] + side[0] * s * thickness + up[0] * u * thickness,
                    base[1] + side[1] * s * thickness + up[1] * u * thickness,
                    base[2] + side[2] * s * thickness + up[2] * u * thickness
            };
        }
        addFace(faces, corners, new int[]{0, 4, 6, 2}, negate(up), color, yaw, pitch, scale);
        addFace(faces, corners, new int[]{1, 3, 7, 5}, up, color, yaw, pitch, scale);
        addFace(faces, corners, new int[]{0, 1, 5, 4}, negate(side), color, yaw, pitch, scale);
        addFace(faces, corners, new int[]{2, 6, 7, 3}, side, color, yaw, pitch, scale);
        addFace(faces, corners, new int[]{0, 2, 3, 1}, negate(direction), color, yaw, pitch, scale);
        addFace(faces, corners, new int[]{4, 5, 7, 6}, direction, color, yaw, pitch, scale);
    }

    private static double[] tilt(double x, double y, double z, double tiltY, double tiltZ) {
        double cosZ = Math.cos(tiltZ);
        double sinZ = Math.sin(tiltZ);
        double x1 = x * cosZ - y * sinZ;
        double y1 = x * sinZ + y * cosZ;
        double cosY = Math.cos(tiltY);
        double sinY = Math.sin(tiltY);
        double x2 = x1 * cosY + z * sinY;
        double z2 = -x1 * sinY + z * cosY;
        return new double[]{x2, y1, z2};
    }

    private static void addFace(List<Face> faces, double[][] corners, int[] order, double[] normal,
                                int color, float yaw, float pitch, double scale) {
        double[][] points = new double[order.length][];
        double depth = 0.0;
        for (int i = 0; i < order.length; i++) {
            double[] corner = corners[order[i]];
            double[] projected = project(corner[0], corner[1], corner[2], yaw, pitch, scale);
            points[i] = new double[]{projected[0], projected[1]};
            depth += projected[2];
        }
        depth /= order.length;

        double[] rotatedNormal = rotate(normal[0], normal[1], normal[2], yaw, pitch);
        double brightness = 0.55 + 0.45 * Math.max(0.0,
                rotatedNormal[0] * LIGHT[0] + rotatedNormal[1] * LIGHT[1] + rotatedNormal[2] * LIGHT[2]);
        faces.add(new Face(points, depth, ElementColor.shade(color, brightness)));
    }

    private static double[] project(double x, double y, double z, float yaw, float pitch, double scale) {
        double[] rotated = rotate(x, y, z, yaw, pitch);
        return new double[]{rotated[0] * scale, -rotated[1] * scale, rotated[2]};
    }

    private static double[] rotate(double x, double y, double z, float yaw, float pitch) {
        double cosYaw = Math.cos(yaw);
        double sinYaw = Math.sin(yaw);
        double x1 = x * cosYaw + z * sinYaw;
        double z1 = -x * sinYaw + z * cosYaw;
        double cosPitch = Math.cos(pitch);
        double sinPitch = Math.sin(pitch);
        double y1 = y * cosPitch - z1 * sinPitch;
        double z2 = y * sinPitch + z1 * cosPitch;
        return new double[]{x1, y1, z2};
    }

    private static double[] normalizeArr(double[] value) {
        return normalize(value[0], value[1], value[2]);
    }

    private static double[] normalize(double x, double y, double z) {
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length < 0.0001) {
            return new double[]{0, 0, 1};
        }
        return new double[]{x / length, y / length, z / length};
    }

    private static double[] cross(double[] first, double[] second) {
        return new double[]{
                first[1] * second[2] - first[2] * second[1],
                first[2] * second[0] - first[0] * second[2],
                first[0] * second[1] - first[1] * second[0]
        };
    }

    private static double[] negate(double[] value) {
        return new double[]{-value[0], -value[1], -value[2]};
    }

    private record Face(double[][] points, double depth, int color) {
    }
}
