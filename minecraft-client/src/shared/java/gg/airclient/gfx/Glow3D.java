package gg.airclient.gfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;


/**
 * Glowing 3D shapes in the world: soft glows, ribbons, rings, beams, shards and stars. Ported from
 * "Versefall" (MIT licence, (c) VerseFall-Development; see META-INF/licenses/versefall-MIT.txt).
 * Shapes are collected during the frame and handed to the world render as additive quads
 * (depth tested, no depth write); the solid pass uses normal alpha blending.
 */
public final class Glow3D {
   private static float[] addBuf = new float[7 * 4096], solidBuf = new float[7 * 1024];
   private static int addLen, solidLen;

   /** Additive glow quads (position + colour), depth tested without writing depth. */
   public static RenderType additiveType() {
      return gg.airclient.compat.Pipes.glowAdditive();
   }

   /** Opaque-looking models made of coloured quads: writing depth. */
   public static RenderType modelType() {
      return gg.airclient.compat.Pipes.glowModel();
   }

   private static void emit(double x, double y, double z, float r, float g, float b, float a) {
      if (solid) {
         if (solidLen + 7 > solidBuf.length) {
            if (solidBuf.length >= 7 * 262144) return;
            solidBuf = java.util.Arrays.copyOf(solidBuf, solidBuf.length * 2);
         }
         put(solidBuf, solidLen, x, y, z, r, g, b, a);
         solidLen += 7;
      } else {
         if (addLen + 7 > addBuf.length) {
            if (addBuf.length >= 7 * 262144) return;
            addBuf = java.util.Arrays.copyOf(addBuf, addBuf.length * 2);
         }
         put(addBuf, addLen, x, y, z, r, g, b, a);
         addLen += 7;
      }
   }

   private static void put(float[] buf, int i, double x, double y, double z, float r, float g, float b, float a) {
      buf[i] = (float) x;
      buf[i + 1] = (float) y;
      buf[i + 2] = (float) z;
      buf[i + 3] = r;
      buf[i + 4] = g;
      buf[i + 5] = b;
      buf[i + 6] = Math.max(0f, Math.min(1f, a));
   }

   private static RenderType type(boolean additive) {
      return additive ? gg.airclient.compat.Pipes.glowAdditive() : gg.airclient.compat.Pipes.glowSolid();
   }

   /** Starts a frame of shapes seen from the camera at x, y, z. */
   public static void begin(double x, double y, double z) {
      camera(x, y, z);
      solid = false;
      addLen = 0;
      solidLen = 0;
      quads = 0;
   }

   /** Hands this frame's shapes to the world render; the pose is camera-relative. */
   public static void flush(PoseStack pose, SubmitNodeCollector collector) {
      if (solidLen >= 28) submit(pose, collector, type(false), java.util.Arrays.copyOf(solidBuf, solidLen - solidLen % 28));
      if (addLen >= 28) submit(pose, collector, type(true), java.util.Arrays.copyOf(addBuf, addLen - addLen % 28));
      addLen = 0;
      solidLen = 0;
      solid = false;
   }

   private static void submit(PoseStack pose, SubmitNodeCollector collector, RenderType t, float[] v) {
      collector.submitCustomGeometry(pose, t, (p, vc) -> {
         for (int i = 0; i < v.length; i += 7) vc.addVertex(p, v[i], v[i + 1], v[i + 2]).setColor(v[i + 3], v[i + 4], v[i + 5], v[i + 6]);
      });
   }

   private static double cx;
   private static double cy;
   private static double cz;
   private static int quads;
   private static boolean solid;
   public static final float[] WHITE = new float[]{1.0F, 1.0F, 1.0F};
   private static final int GN = 14;
   private static final double[] GC = new double[15];
   private static final double[] GS = new double[15];
   private static final double[] DC = new double[9];
   private static final double[] DS = new double[9];

   private Glow3D() {
   }

   public static void camera(double x, double y, double z) {
      cx = x;
      cy = y;
      cz = z;
   }

   public static int quads() {
      return quads;
   }

   public static void solidPass(boolean on) {
      solid = on;
      additive(!on);
   }

   public static boolean solid() {
      return solid;
   }

   public static void additive(boolean on) {
   }

   public static float[] rgb(int argb) {
      return new float[]{(argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F};
   }

   public static float[] mix(float[] a, float[] b, float t) {
      return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
   }

   public static float[] vivid(float[] c, float amount) {
      float l = c[0] * 0.3F + c[1] * 0.59F + c[2] * 0.11F;
      float[] o = new float[3];

      for (int i = 0; i < 3; i++) {
         o[i] = Math.max(0.0F, Math.min(1.0F, l + (c[i] - l) * amount));
      }

      return o;
   }

   public static float[] whiter(float[] a, float t) {
      return mix(a, WHITE, t);
   }

   private static void v(double x, double y, double z, float[] c, float a) {
      emit(x - cx, y - cy, z - cz, c[0], c[1], c[2], solid ? a * 0.85F : a);
   }

   private static void quad(
      double[] a, double[] b, double[] c, double[] d, float[] ca, float[] cb, float[] cc, float[] cd, float aa, float ab, float ac, float ad
   ) {
      v(a[0], a[1], a[2], ca, aa);
      v(b[0], b[1], b[2], cb, ab);
      v(c[0], c[1], c[2], cc, ac);
      v(d[0], d[1], d[2], cd, ad);
      quads++;
   }

   public static double[] basis(double x, double y, double z) {
      double vx = x - cx;
      double vy = y - cy;
      double vz = z - cz;
      double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
      if (l < 1.0E-6) {
         return new double[]{1.0, 0.0, 0.0, 0.0, 1.0, 0.0};
      } else {
         vx /= l;
         vy /= l;
         vz /= l;
         double rx = -vz;
         double ry = 0.0;
         double rz = vx;
         double rl = Math.sqrt(rx * rx + vx * vx);
         if (rl < 1.0E-6) {
            rx = 1.0;
            rz = 0.0;
            rl = 1.0;
         }

         rx /= rl;
         rz /= rl;
         double ux = ry * vz - rz * vy;
         double uy = rz * vx - rx * vz;
         double uz = rx * vy - ry * vx;
         return new double[]{rx, ry, rz, ux, uy, uz};
      }
   }

   public static double distance(double x, double y, double z) {
      double dx = x - cx;
      double dy = y - cy;
      double dz = z - cz;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public static void glow(double x, double y, double z, double radius, float[] c, float alpha) {
      if (!solid && !(alpha <= 0.004F) && !(radius <= 0.0)) {
         double vx = x - cx;
         double vy = y - cy;
         double vz = z - cz;
         double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
         double rx = 1.0;
         double rz = 0.0;
         double ux = 0.0;
         double uy = 1.0;
         double uz = 0.0;
         if (l > 1.0E-6) {
            vx /= l;
            vy /= l;
            vz /= l;
            double rl = Math.sqrt(vz * vz + vx * vx);
            if (rl > 1.0E-6) {
               rx = -vz / rl;
               rz = vx / rl;
            }

            ux = -rz * vy;
            uy = rz * vx - rx * vz;
            uz = rx * vy;
         }

         float r = c[0];
         float g = c[1];
         float b = c[2];
         float am = alpha * 0.34F;
         double m = radius * 0.32;

         for (int i = 0; i < 14; i++) {
            double o0x = rx * GC[i] + ux * GS[i];
            double o0y = uy * GS[i];
            double o0z = rz * GC[i] + uz * GS[i];
            double o1x = rx * GC[i + 1] + ux * GS[i + 1];
            double o1y = uy * GS[i + 1];
            double o1z = rz * GC[i + 1] + uz * GS[i + 1];
            vtx(x, y, z, r, g, b, alpha);
            vtx(x, y, z, r, g, b, alpha);
            vtx(x + o0x * m, y + o0y * m, z + o0z * m, r, g, b, am);
            vtx(x + o1x * m, y + o1y * m, z + o1z * m, r, g, b, am);
            vtx(x + o0x * m, y + o0y * m, z + o0z * m, r, g, b, am);
            vtx(x + o0x * radius, y + o0y * radius, z + o0z * radius, r, g, b, 0.0F);
            vtx(x + o1x * radius, y + o1y * radius, z + o1z * radius, r, g, b, 0.0F);
            vtx(x + o1x * m, y + o1y * m, z + o1z * m, r, g, b, am);
            quads += 2;
         }
      }
   }

   private static void vtx(double x, double y, double z, float r, float g, float b, float a) {
      emit(x - cx, y - cy, z - cz, r, g, b, solid ? a * 0.85F : a);
   }

   public static void dot(double x, double y, double z, double radius, float[] c, float alpha) {
      if (!(alpha <= 0.004F) && !(radius <= 0.0)) {
         double vx = x - cx;
         double vy = y - cy;
         double vz = z - cz;
         double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
         double rx = 1.0;
         double rz = 0.0;
         double ux = 0.0;
         double uy = 1.0;
         double uz = 0.0;
         if (l > 1.0E-6) {
            vx /= l;
            vy /= l;
            vz /= l;
            double rl = Math.sqrt(vz * vz + vx * vx);
            if (rl > 1.0E-6) {
               rx = -vz / rl;
               rz = vx / rl;
            }

            ux = -rz * vy;
            uy = rz * vx - rx * vz;
            uz = rx * vy;
         }

         float r = c[0];
         float g = c[1];
         float b = c[2];

         for (int i = 0; i < 8; i++) {
            vtx(x, y, z, r, g, b, alpha);
            vtx(x, y, z, r, g, b, alpha);
            vtx(x + (rx * DC[i] + ux * DS[i]) * radius, y + uy * DS[i] * radius, z + (rz * DC[i] + uz * DS[i]) * radius, r, g, b, 0.0F);
            vtx(x + (rx * DC[i + 1] + ux * DS[i + 1]) * radius, y + uy * DS[i + 1] * radius, z + (rz * DC[i + 1] + uz * DS[i + 1]) * radius, r, g, b, 0.0F);
            quads++;
         }
      }
   }

   public static void light(double x, double y, double z, double core, double halo, float[] c, float alpha) {
      glow(x, y, z, halo, c, alpha * 0.32F);
      glow(x, y, z, core, whiter(c, 0.7F), alpha);
   }

   public static void pool(double x, double y, double z, double radius, float[] c, float alpha) {
      if (!solid && !(alpha <= 0.004F)) {
         int n = 28;
         double[] o = new double[]{x, y, z};

         for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2.0 / n;
            double a1 = (i + 1) * Math.PI * 2.0 / n;
            double[] m0 = new double[]{x + Math.cos(a0) * radius * 0.35, y, z + Math.sin(a0) * radius * 0.35};
            double[] m1 = new double[]{x + Math.cos(a1) * radius * 0.35, y, z + Math.sin(a1) * radius * 0.35};
            double[] r0 = new double[]{x + Math.cos(a0) * radius, y, z + Math.sin(a0) * radius};
            double[] r1 = new double[]{x + Math.cos(a1) * radius, y, z + Math.sin(a1) * radius};
            quad(o, o, m0, m1, c, c, c, c, alpha, alpha, alpha * 0.4F, alpha * 0.4F);
            quad(m0, r0, r1, m1, c, c, c, c, alpha * 0.4F, 0.0F, 0.0F, alpha * 0.4F);
         }
      }
   }

   public static void ribbon(double[][] p, double[] w, float[][] c, float[] a) {
      int n = p.length;
      if (n >= 2) {
         double[][] side = new double[n][];

         for (int i = 0; i < n; i++) {
            double[] q0 = p[Math.max(0, i - 1)];
            double[] q1 = p[Math.min(n - 1, i + 1)];
            double tx = q1[0] - q0[0];
            double ty = q1[1] - q0[1];
            double tz = q1[2] - q0[2];
            double vx = p[i][0] - cx;
            double vy = p[i][1] - cy;
            double vz = p[i][2] - cz;
            double sx = ty * vz - tz * vy;
            double sy = tz * vx - tx * vz;
            double sz = tx * vy - ty * vx;
            double l = Math.sqrt(sx * sx + sy * sy + sz * sz);
            side[i] = l < 1.0E-9 ? new double[]{0.0, 0.0, 0.0} : new double[]{sx / l * w[i], sy / l * w[i], sz / l * w[i]};
         }

         for (int i = 0; i < n - 1; i++) {
            if (!(a[i] <= 0.004F) || !(a[i + 1] <= 0.004F)) {
               double[] p0 = p[i];
               double[] p1 = p[i + 1];
               double[] l0 = new double[]{p0[0] + side[i][0], p0[1] + side[i][1], p0[2] + side[i][2]};
               double[] l1 = new double[]{p1[0] + side[i + 1][0], p1[1] + side[i + 1][1], p1[2] + side[i + 1][2]};
               double[] r0 = new double[]{p0[0] - side[i][0], p0[1] - side[i][1], p0[2] - side[i][2]};
               double[] r1 = new double[]{p1[0] - side[i + 1][0], p1[1] - side[i + 1][1], p1[2] - side[i + 1][2]};
               quad(l0, p0, p1, l1, c[i], c[i], c[i + 1], c[i + 1], 0.0F, a[i], a[i + 1], 0.0F);
               quad(p0, r0, r1, p1, c[i], c[i], c[i + 1], c[i + 1], a[i], 0.0F, 0.0F, a[i + 1]);
            }
         }
      }
   }

   public static void flatRing(double x, double y, double z, double radius, double thick, float[] c, float alpha) {
      if (!(alpha <= 0.004F) && !(radius <= 0.0)) {
         int n = Math.max(24, Math.min(96, (int)(radius * 28.0)));
         double in = Math.max(0.0, radius - thick);
         double out = radius + thick;

         for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2.0 / n;
            double a1 = (i + 1) * Math.PI * 2.0 / n;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);
            double[] i0 = new double[]{x + c0 * in, y, z + s0 * in};
            double[] i1 = new double[]{x + c1 * in, y, z + s1 * in};
            double[] m0 = new double[]{x + c0 * radius, y, z + s0 * radius};
            double[] m1 = new double[]{x + c1 * radius, y, z + s1 * radius};
            double[] o0 = new double[]{x + c0 * out, y, z + s0 * out};
            double[] o1 = new double[]{x + c1 * out, y, z + s1 * out};
            quad(i0, m0, m1, i1, c, c, c, c, 0.0F, alpha, alpha, 0.0F);
            quad(m0, o0, o1, m1, c, c, c, c, alpha, 0.0F, 0.0F, alpha);
         }
      }
   }

   public static void flatRing(double x, double y, double z, double radius, double thick, float[][] cols, float alpha) {
      if (!(alpha <= 0.004F) && !(radius <= 0.0)) {
         int n = Math.max(36, Math.min(96, (int)(radius * 28.0)));
         double in = Math.max(0.0, radius - thick);
         double out = radius + thick;

         for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2.0 / n;
            double a1 = (i + 1) * Math.PI * 2.0 / n;
            float[] k0 = around(cols, (double)i / n);
            float[] k1 = around(cols, (double)(i + 1) / n);
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);
            double[] i0 = new double[]{x + c0 * in, y, z + s0 * in};
            double[] i1 = new double[]{x + c1 * in, y, z + s1 * in};
            double[] m0 = new double[]{x + c0 * radius, y, z + s0 * radius};
            double[] m1 = new double[]{x + c1 * radius, y, z + s1 * radius};
            double[] o0 = new double[]{x + c0 * out, y, z + s0 * out};
            double[] o1 = new double[]{x + c1 * out, y, z + s1 * out};
            quad(i0, m0, m1, i1, k0, k0, k1, k1, 0.0F, alpha, alpha, 0.0F);
            quad(m0, o0, o1, m1, k0, k0, k1, k1, alpha, 0.0F, 0.0F, alpha);
         }
      }
   }

   private static float[] around(float[][] cols, double f) {
      double at = f * cols.length;
      int i = (int)Math.floor(at) % cols.length;
      return mix(cols[i], cols[(i + 1) % cols.length], (float)(at - Math.floor(at)));
   }

   public static void flatArc(double x, double y, double z, double radius, double a0, double a1, double thick, float[] c, float alpha) {
      if (!(alpha <= 0.004F) && !(radius <= 0.0)) {
         int n = Math.max(4, (int)(Math.abs(a1 - a0) * radius * 5.0));
         double in = Math.max(0.0, radius - thick);
         double out = radius + thick;

         for (int i = 0; i < n; i++) {
            double b0 = a0 + (a1 - a0) * i / n;
            double b1 = a0 + (a1 - a0) * (i + 1) / n;
            float e0 = alpha * (float)Math.min(1.0, Math.min(i, n - i) / 2.0 + 0.0);
            float e1 = alpha * (float)Math.min(1.0, Math.min(i + 1, n - i - 1) / 2.0 + 0.0);
            double c0 = Math.cos(b0);
            double s0 = Math.sin(b0);
            double c1 = Math.cos(b1);
            double s1 = Math.sin(b1);
            double[] i0 = new double[]{x + c0 * in, y, z + s0 * in};
            double[] i1 = new double[]{x + c1 * in, y, z + s1 * in};
            double[] m0 = new double[]{x + c0 * radius, y, z + s0 * radius};
            double[] m1 = new double[]{x + c1 * radius, y, z + s1 * radius};
            double[] o0 = new double[]{x + c0 * out, y, z + s0 * out};
            double[] o1 = new double[]{x + c1 * out, y, z + s1 * out};
            quad(i0, m0, m1, i1, c, c, c, c, 0.0F, e0, e1, 0.0F);
            quad(m0, o0, o1, m1, c, c, c, c, e0, 0.0F, 0.0F, e1);
         }
      }
   }

   public static void facingRing(double x, double y, double z, double radius, double thick, float[] c, float alpha) {
      if (!(alpha <= 0.004F) && !(radius <= 0.0)) {
         double[] b = basis(x, y, z);
         int n = Math.max(24, Math.min(96, (int)(radius * 28.0)));
         double in = Math.max(0.0, radius - thick);
         double out = radius + thick;

         for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2.0 / n;
            double a1 = (i + 1) * Math.PI * 2.0 / n;
            double[] d0 = new double[]{
               b[0] * Math.cos(a0) + b[3] * Math.sin(a0), b[1] * Math.cos(a0) + b[4] * Math.sin(a0), b[2] * Math.cos(a0) + b[5] * Math.sin(a0)
            };
            double[] d1 = new double[]{
               b[0] * Math.cos(a1) + b[3] * Math.sin(a1), b[1] * Math.cos(a1) + b[4] * Math.sin(a1), b[2] * Math.cos(a1) + b[5] * Math.sin(a1)
            };
            double[] i0 = new double[]{x + d0[0] * in, y + d0[1] * in, z + d0[2] * in};
            double[] i1 = new double[]{x + d1[0] * in, y + d1[1] * in, z + d1[2] * in};
            double[] m0 = new double[]{x + d0[0] * radius, y + d0[1] * radius, z + d0[2] * radius};
            double[] m1 = new double[]{x + d1[0] * radius, y + d1[1] * radius, z + d1[2] * radius};
            double[] o0 = new double[]{x + d0[0] * out, y + d0[1] * out, z + d0[2] * out};
            double[] o1 = new double[]{x + d1[0] * out, y + d1[1] * out, z + d1[2] * out};
            quad(i0, m0, m1, i1, c, c, c, c, 0.0F, alpha, alpha, 0.0F);
            quad(m0, o0, o1, m1, c, c, c, c, alpha, 0.0F, 0.0F, alpha);
         }
      }
   }

   public static void beam(double x, double y, double z, double height, double width, float[] c, float alpha) {
      if (!(alpha <= 0.004F)) {
         int n = 12;
         double[][] p = new double[n + 1][];
         double[] w = new double[n + 1];
         float[][] cs = new float[n + 1][];
         float[] a = new float[n + 1];

         for (int i = 0; i <= n; i++) {
            double k = (double)i / n;
            p[i] = new double[]{x, y + height * k, z};
            w[i] = width * (1.0 - 0.45 * k);
            cs[i] = c;
            a[i] = alpha * (float)Math.pow(1.0 - k, 1.4) * (float)Math.min(1.0, k * 12.0 + 0.35);
         }

         ribbon(p, w, cs, a);
      }
   }

   public static void shard(double x, double y, double z, double[] dir, double len, double wid, float[] c, float alpha) {
      if (!(alpha <= 0.004F)) {
         double vx = x - cx;
         double vy = y - cy;
         double vz = z - cz;
         double sx = dir[1] * vz - dir[2] * vy;
         double sy = dir[2] * vx - dir[0] * vz;
         double sz = dir[0] * vy - dir[1] * vx;
         double l = Math.sqrt(sx * sx + sy * sy + sz * sz);
         if (!(l < 1.0E-9)) {
            sx = sx / l * wid * 0.5;
            sy = sy / l * wid * 0.5;
            sz = sz / l * wid * 0.5;
            double[] o = new double[]{x, y, z};
            double[] tip = new double[]{x + dir[0] * len * 0.6, y + dir[1] * len * 0.6, z + dir[2] * len * 0.6};
            double[] tail = new double[]{x - dir[0] * len * 0.4, y - dir[1] * len * 0.4, z - dir[2] * len * 0.4};
            double[] left = new double[]{x + sx, y + sy, z + sz};
            double[] right = new double[]{x - sx, y - sy, z - sz};
            float[] lit = whiter(c, 0.4F);
            float[] dark = mix(c, new float[]{0.1F, 0.1F, 0.2F}, 0.25F);
            quad(o, o, tip, left, lit, lit, lit, lit, alpha, alpha, alpha * 0.7F, alpha * 0.55F);
            quad(o, o, left, tail, lit, lit, c, c, alpha, alpha, alpha * 0.55F, alpha * 0.3F);
            quad(o, o, tail, right, dark, dark, dark, dark, alpha * 0.8F, alpha * 0.8F, alpha * 0.25F, alpha * 0.4F);
            quad(o, o, right, tip, dark, dark, c, c, alpha * 0.8F, alpha * 0.8F, alpha * 0.4F, alpha * 0.6F);
         }
      }
   }

   public static void star(double x, double y, double z, double size, double turn, float[] c, float alpha) {
      if (!(alpha <= 0.004F)) {
         double[] b = basis(x, y, z);
         double[] o = new double[]{x, y, z};
         float[] hot = whiter(c, 0.6F);

         for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2.0;
            double a0 = a - 0.32;
            double a1 = a + 0.32;
            double[] tip = new double[]{
               x + (b[0] * Math.cos(a) + b[3] * Math.sin(a)) * size,
               y + (b[1] * Math.cos(a) + b[4] * Math.sin(a)) * size,
               z + (b[2] * Math.cos(a) + b[5] * Math.sin(a)) * size
            };
            double[] s0 = new double[]{
               x + (b[0] * Math.cos(a0) + b[3] * Math.sin(a0)) * size * 0.16,
               y + (b[1] * Math.cos(a0) + b[4] * Math.sin(a0)) * size * 0.16,
               z + (b[2] * Math.cos(a0) + b[5] * Math.sin(a0)) * size * 0.16
            };
            double[] s1 = new double[]{
               x + (b[0] * Math.cos(a1) + b[3] * Math.sin(a1)) * size * 0.16,
               y + (b[1] * Math.cos(a1) + b[4] * Math.sin(a1)) * size * 0.16,
               z + (b[2] * Math.cos(a1) + b[5] * Math.sin(a1)) * size * 0.16
            };
            quad(o, s0, tip, s1, hot, hot, c, hot, alpha, alpha * 0.8F, 0.0F, alpha * 0.8F);
         }

         glow(x, y, z, size * 0.55, c, alpha * 0.35F);
      }
   }

   public static void heart(double x, double y, double z, double size, double turn, float[] c, float alpha) {
      if (!(alpha <= 0.004F)) {
         double[] b = basis(x, y, z);
         double[] o = new double[]{x, y - size * 0.08, z};
         int n = 24;
         double[][] rim = new double[n][];
         double cr = Math.cos(turn);
         double sr = Math.sin(turn);

         for (int i = 0; i < n; i++) {
            double t = i * Math.PI * 2.0 / n;
            double hx = 16.0 * Math.pow(Math.sin(t), 3.0) / 34.0 * size;
            double hy = (13.0 * Math.cos(t) - 5.0 * Math.cos(2.0 * t) - 2.0 * Math.cos(3.0 * t) - Math.cos(4.0 * t)) / 34.0 * size;
            double rx = hx * cr - hy * sr;
            double ry = hx * sr + hy * cr;
            rim[i] = new double[]{x + b[0] * rx + b[3] * ry, y + b[1] * rx + b[4] * ry, z + b[2] * rx + b[5] * ry};
         }

         glow(x, y, z, size * 1.1, c, alpha * 0.25F);
         float[] hot = whiter(c, 0.35F);

         for (int i = 0; i < n; i++) {
            quad(o, o, rim[i], rim[(i + 1) % n], hot, hot, c, c, alpha, alpha, alpha * 0.9F, alpha * 0.9F);
         }
      }
   }

   public static void face(double[] a, double[] b, double[] c, double[] d, float[] col, float alpha) {
      if (alpha > 0.004F) {
         quad(a, b, c, d, col, col, col, col, alpha, alpha, alpha, alpha);
      }
   }

   public static void card(double[] a, double[] b, double[] c, double[] d, float[] mid, float[] edge, float alpha) {
      double[] o = new double[]{(a[0] + c[0]) / 2.0, (a[1] + c[1]) / 2.0, (a[2] + c[2]) / 2.0};
      quad(o, o, a, b, mid, mid, edge, edge, alpha, alpha, alpha * 0.85F, alpha * 0.85F);
      quad(o, o, b, c, mid, mid, edge, edge, alpha, alpha, alpha * 0.85F, alpha * 0.85F);
      quad(o, o, c, d, mid, mid, edge, edge, alpha, alpha, alpha * 0.85F, alpha * 0.85F);
      quad(o, o, d, a, mid, mid, edge, edge, alpha, alpha, alpha * 0.85F, alpha * 0.85F);
   }

   public static double ease(double p) {
      p = Math.max(0.0, Math.min(1.0, p));
      return 1.0 - Math.pow(1.0 - p, 3.0);
   }

   public static double smooth(double a, double b, double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
      return t * t * (3.0 - 2.0 * t);
   }

   static {
      for (int i = 0; i <= 14; i++) {
         GC[i] = Math.cos(i * Math.PI * 2.0 / 14.0);
         GS[i] = Math.sin(i * Math.PI * 2.0 / 14.0);
      }

      for (int i = 0; i <= 8; i++) {
         DC[i] = Math.cos(i * Math.PI / 4.0);
         DS[i] = Math.sin(i * Math.PI / 4.0);
      }
   }
}
