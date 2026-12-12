package com.agsl.elesora.substance.compound;

import java.util.ArrayList;
import java.util.List;

public final class MoleculeLayout3D {
    private static final int ITERATIONS = 160;
    private static final double REPULSION = 3.0;
    private static final double SPRING = 0.6;
    private static final double REST_PADDING = 1.55;
    private static final double REST_LENGTH = 4.0;
    private static final double STEP = 0.08;
    private static final double BOUND = 8.0;

    private MoleculeLayout3D() {
    }

    public static List<Atom> relax(List<Atom> atoms, List<Bond> bonds, List<Double> radius) {
        int n = atoms.size();
        if (n == 0) {
            return List.of();
        }
        if (n == 1) {
            Atom only = atoms.getFirst();
            return List.of(new Atom(only.index(), only.elementIndex(), 0.0F, 0.0F, 0.0F));
        }

        double[][] position = new double[n][3];
        boolean degenerate = true;
        for (int i = 0; i < n; i++) {
            position[i][0] = atoms.get(i).x();
            position[i][1] = atoms.get(i).y();
            position[i][2] = atoms.get(i).z();
            if (Math.abs(position[i][0]) + Math.abs(position[i][1]) + Math.abs(position[i][2]) > 0.001) {
                degenerate = false;
            }
        }
        if (degenerate) {
            double golden = Math.PI * (1.0 + Math.sqrt(5.0));
            for (int i = 0; i < n; i++) {
                double t = (i + 0.5) / n;
                double phi = Math.acos(1.0 - 2.0 * t);
                double theta = golden * i;
                double shell = 1.2 + radius.get(i);
                position[i][0] = Math.sin(phi) * Math.cos(theta) * shell;
                position[i][1] = Math.cos(phi) * shell;
                position[i][2] = Math.sin(phi) * Math.sin(theta) * shell;
            }
        }

        int[] a = new int[bonds.size()];
        int[] b = new int[bonds.size()];
        double[] rest = new double[bonds.size()];
        for (int i = 0; i < bonds.size(); i++) {
            Bond bond = bonds.get(i);
            a[i] = bond.a();
            b[i] = bond.b();
            double sum = radius.get(bond.a()) + radius.get(bond.b());
            rest[i] = REST_PADDING + sum;
        }

        double[][] force = new double[n][3];
        for (int iteration = 0; iteration < 240; iteration++) {
            for (double[] row : force) {
                row[0] = 0.0;
                row[1] = 0.0;
                row[2] = 0.0;
            }
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    double dx = position[i][0] - position[j][0];
                    double dy = position[i][1] - position[j][1];
                    double dz = position[i][2] - position[j][2];
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.0001;
                    double contact = radius.get(i) + radius.get(j);
                    if (distance >= contact) {
                        continue;
                    }
                    double magnitude = REPULSION * (contact - distance) / contact / distance;
                    force[i][0] += dx * magnitude;
                    force[i][1] += dy * magnitude;
                    force[i][2] += dz * magnitude;
                    force[j][0] -= dx * magnitude;
                    force[j][1] -= dy * magnitude;
                    force[j][2] -= dz * magnitude;
                }
            }
            for (int i = 0; i < bonds.size(); i++) {
                double dx = position[b[i]][0] - position[a[i]][0];
                double dy = position[b[i]][1] - position[a[i]][1];
                double dz = position[b[i]][2] - position[a[i]][2];
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.0001;
                double magnitude = SPRING * (distance - rest[i]) / distance;
                force[a[i]][0] += dx * magnitude;
                force[a[i]][1] += dy * magnitude;
                force[a[i]][2] += dz * magnitude;
                force[b[i]][0] -= dx * magnitude;
                force[b[i]][1] -= dy * magnitude;
                force[b[i]][2] -= dz * magnitude;
            }
            for (int i = 0; i < n; i++) {
                for (int axis = 0; axis < 3; axis++) {
                    position[i][axis] += force[i][axis] * STEP;
                }
            }
        }
        return center(atoms, position, n);
    }

    public static List<Atom> layout(List<Atom> atoms, List<Bond> bonds) {
        int n = atoms.size();
        if (n == 0) {
            return List.of();
        }
        if (n == 1) {
            return List.of(new Atom(atoms.getFirst().index(), atoms.getFirst().elementIndex(), 0.0F, 0.0F, 0.0F));
        }

        double[][] position = new double[n][3];
        double golden = Math.PI * (1.0 + Math.sqrt(5.0));
        for (int i = 0; i < n; i++) {
            double t = (i + 0.5) / n;
            double phi = Math.acos(1.0 - 2.0 * t);
            double theta = golden * i;
            position[i][0] = Math.sin(phi) * Math.cos(theta) * REST_LENGTH;
            position[i][1] = Math.cos(phi) * REST_LENGTH;
            position[i][2] = Math.sin(phi) * Math.sin(theta) * REST_LENGTH;
        }

        double[][] force = new double[n][3];
        for (int iteration = 0; iteration < ITERATIONS; iteration++) {
            for (double[] row : force) {
                row[0] = 0.0;
                row[1] = 0.0;
                row[2] = 0.0;
            }
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    double dx = position[i][0] - position[j][0];
                    double dy = position[i][1] - position[j][1];
                    double dz = position[i][2] - position[j][2];
                    double distanceSq = dx * dx + dy * dy + dz * dz + 0.01;
                    double magnitude = REPULSION / distanceSq;
                    force[i][0] += dx * magnitude;
                    force[i][1] += dy * magnitude;
                    force[i][2] += dz * magnitude;
                    force[j][0] -= dx * magnitude;
                    force[j][1] -= dy * magnitude;
                    force[j][2] -= dz * magnitude;
                }
            }
            for (Bond bond : bonds) {
                int i = bond.a();
                int j = bond.b();
                double dx = position[j][0] - position[i][0];
                double dy = position[j][1] - position[i][1];
                double dz = position[j][2] - position[i][2];
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz) + 0.0001;
                double magnitude = SPRING * (distance - REST_LENGTH) / distance;
                force[i][0] += dx * magnitude;
                force[i][1] += dy * magnitude;
                force[i][2] += dz * magnitude;
                force[j][0] -= dx * magnitude;
                force[j][1] -= dy * magnitude;
                force[j][2] -= dz * magnitude;
            }
            for (int i = 0; i < n; i++) {
                for (int axis = 0; axis < 3; axis++) {
                    position[i][axis] += force[i][axis] * STEP;
                }
            }
        }

        return center(atoms, position, n);
    }

    private static List<Atom> center(List<Atom> atoms, double[][] position, int n) {
        double centerX = 0.0;
        double centerY = 0.0;
        double centerZ = 0.0;
        for (double[] point : position) {
            centerX += point[0];
            centerY += point[1];
            centerZ += point[2];
        }
        centerX /= n;
        centerY /= n;
        centerZ /= n;

        double max = 0.0001;
        for (double[] point : position) {
            max = Math.max(max, Math.abs(point[0] - centerX));
            max = Math.max(max, Math.abs(point[1] - centerY));
            max = Math.max(max, Math.abs(point[2] - centerZ));
        }
        double scale = max > BOUND * 2 ? BOUND * 2 / max : 1.0;

        List<Atom> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            result.add(new Atom(atoms.get(i).index(), atoms.get(i).elementIndex(),
                    (float) ((position[i][0] - centerX) * scale),
                    (float) ((position[i][1] - centerY) * scale),
                    (float) ((position[i][2] - centerZ) * scale)));
        }
        return List.copyOf(result);
    }
}
