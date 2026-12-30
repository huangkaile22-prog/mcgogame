package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mcgogame.McGo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** A grip-local hand. Each section is an ellipse across the bone, in milliblocks.
 * The two working fingers follow the stone, never the shoulder-to-board distance. */
final class GoHandMesh {
    private static final int SIDES = 12;
    private static final double[] SIN = new double[SIDES], COS = new double[SIDES];
    private static final int SKIN = 0xf2b38a, PAD = 0xffc6a1, NAIL = 0xffdbc0, SHADE = 0xd69172;
    private static final Vec3 CAMERA = new Vec3(0, 0, 1);
    static {
        for (int i = 0; i < SIDES; i++) {
            SIN[i] = Math.sin(i * Math.PI * 2 / SIDES);
            COS[i] = Math.cos(i * Math.PI * 2 / SIDES);
        }
    }

    record Grip(Vec3 center, Vec3 back, Vec3 up, boolean right, double unit, double half,
                double open, double slide) {
        Vec3 wrist() { return center.add(back.scale(152 * unit)); }
    }

    static void submit(PoseStack pose, SubmitNodeCollector queue, Grip grip, Vec3 shoulder) {
        queue.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(McGo.id("textures/display/pixel.png")),
            (view, out) -> new GoHandMesh(view, out, grip, 0xf000f0, false).draw(shoulder));
    }

    static void submitAvatar(PoseStack pose, SubmitNodeCollector queue, Grip grip, Identifier skin, int light,
                             Vec3 elbow) {
        queue.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(skin),
            (view, out) -> new GoHandMesh(view, out, grip, light, true).draw(elbow));
    }

    private final PoseStack.Pose view;
    private final VertexConsumer out;
    private final Grip grip;
    private final boolean avatar;
    private final int light;
    private final Vec3 x, y, z;
    private final float[] positions = new float[6 * SIDES], normals = new float[6 * SIDES];
    private final int[] colors = new int[2 * SIDES];

    private GoHandMesh(PoseStack.Pose view, VertexConsumer out, Grip grip, int light, boolean avatar) {
        this.view = view;
        this.out = out;
        this.grip = grip;
        this.light = light;
        this.avatar = avatar;
        x = grip.back();
        Vec3 lateral = x.cross(grip.up()).normalize();
        y = lateral.cross(x);
        z = grip.right() ? lateral : lateral.reverse();
    }

    private Vec3 at(double a, double b, double c) {
        double u = grip.unit();
        return grip.center().add(x.scale(a*u)).add(y.scale(b*u)).add(z.scale(c*u));
    }

    private record Section(Vec3 center, double width, double height, int rgb) {}

    private Section part(double a, double b, double c, double w, double h, int color) {
        return new Section(at(a,b,c), w, h, color);
    }

    private void draw(Vec3 anchor) {
        Vec3 wrist = grip.wrist();
        palmAndArm(anchor, wrist);

        double open = grip.open(), slide = grip.slide();
        double half = grip.half();
        // Middle finger rests on the crown. The index slips around the rim before touchdown.
        double top = half + 6 + open * 9;
        double tx = 3 + open * 4;
        tube(z, part(86,22,-6,14,13,SKIN), part(72,25,-6,12,12,SKIN),
            part(47,31+open*3,-6,10.6,10.5,SKIN), part(40,31+open*3,-5,10.6,10.5,SKIN),
            part(25,top*.57+13,-4,9.6,9.6,SKIN), part(19,top*.7+9,-3,9.4,9.4,SKIN),
            part(tx+5,top+1,-2,8.6,8.5,PAD), part(tx,top,-2,7.6,7.3,PAD),
            part(tx-4,top,-2,5,4.9,PAD), part(tx-6,top,-2,1.7,1.8,PAD));
        tube(z, part(tx+14,top+10,-2,3.9,1,SKIN), part(tx+10,top+9.8,-2,5.8,1.5,NAIL),
            part(tx+2,top+8,-2,5.6,1.3,NAIL), part(tx,top+7.6,-2,3.8,.7,NAIL));

        double ix = 7 + 27*slide, iy = -half - 5.3 + slide*(half+17), iz = 3 + 20*slide;
        tube(z, part(86,13,17,14,13,SKIN), part(69,10,16,11.5,11.5,SKIN),
            part(50+10*slide,iy*.45+5+slide*5,12+slide*10,10.6,10.4,SKIN),
            part(39+16*slide,iy*.78+3+slide*3,10+slide*16,10,10,SKIN),
            part(ix+16,iy,iz+3,9.4,9.4,SKIN), part(ix+7,iy-1,iz,9.1,8.8,PAD),
            part(ix,iy,iz,8,7.6,PAD), part(ix-4,iy,iz,5,5,PAD),
            part(ix-6,iy,iz,1.6,1.8,PAD));

        // Relaxed ring and little fingers have separate proximal and distal folds.
        for (int i=0; i<2; i++) {
            double a = 14*i, b = -4*i + open*4, c = -25-17*i, r = 10.2-1.1*i;
            tube(z, part(88+a,22+b,c+8,r+2,r+2,SKIN), part(71+a,28+b,c,r+1,r+1,SKIN),
                part(49+a,37+b,c-2,r,r,SKIN), part(40+a,35+b,c-2,r,r,SKIN),
                part(33+a,25+b,c-1,r-1,r-1,SKIN), part(32+a,12+b,c,r-1,r-1,SKIN),
                part(37+a,4+b,c+1,r-1,r-1,SKIN), part(49+a,-3+b,c+4,r-2,r-2,PAD),
                part(55+a,-3+b,c+5,4,4,PAD));
        }
        // Thumb opposes the curled fingers, without pinching the stone.
        double bend = open * 5;
        tube(z, part(141,1,16,13,14,SKIN), part(126,3,24,17,18,SKIN),
            part(111,4,30,18,18,SKIN), part(100,-1,35,15,15,SKIN),
            part(89,-8,37+bend,13,13,SKIN), part(77,-12,35+bend,12,12,PAD),
            part(70,-12,30+bend,10,10,PAD), part(66,-10,27+bend,4,4,PAD));
        tube(y, part(86,-8,48+bend,4,1,SKIN), part(82,-9,48+bend,7,1.6,NAIL),
            part(74,-11,45+bend,6.5,1.6,NAIL), part(71,-11,42+bend,4,.9,NAIL));
    }

    private void palmAndArm(Vec3 anchor, Vec3 wrist) {
        // Third person shares its elbow with the skinned upper arm.
        Vec3 elbow = avatar ? anchor
            : wrist.lerp(anchor,.61).add(grip.right() ? .050 : -.050,-.009,0);
        // One continuous surface through the wrist; no end face cuts through the palm in flexion.
        tube(z, part(59,16,-3,14,6,SHADE), part(64,16,-3,27,13,SKIN),
            part(74,17,-3,37,19,SKIN), part(86,15,-3,43,25,SKIN),
            part(106,10,0,43,29,SKIN), part(124,5,1,38,28,SKIN),
            part(140,1,0,33,25.5,SKIN), new Section(wrist,32,25,SKIN),
            new Section(wrist.lerp(elbow,.10),35,29,SKIN),
            new Section(wrist.lerp(elbow,.38),39,34,SKIN),
            new Section(wrist.lerp(elbow,.56),42,38,SHADE));
        if (avatar) return;
        Vec3 axis = elbow.subtract(wrist).normalize();
        Vec3 guide = Math.abs(axis.dot(CAMERA)) > .94 ? new Vec3(1,0,0) : CAMERA;
        // Indigo cloth, piping and a turned edge. Keep the base anchored outside the viewport.
        tube(guide, new Section(wrist.lerp(elbow,.20),30,24,0x293644),
            new Section(wrist.lerp(elbow,.21),45,40,0x293644),
            new Section(wrist.lerp(elbow,.23),48,43,0x9ab8b8),
            new Section(wrist.lerp(elbow,.31),50,45,0x839ea7),
            new Section(wrist.lerp(elbow,.32),50,45,0x243444),
            new Section(wrist.lerp(elbow,.335),52,47,0xe1bc79),
            new Section(wrist.lerp(elbow,.355),52,47,0xebcf94),
            new Section(wrist.lerp(elbow,.365),52,47,0x314555),
            new Section(wrist.lerp(elbow,.80),58,54,0x466174),
            new Section(elbow,60,56,0x334958), new Section(anchor,78,73,0x293c4a));
    }

    private void tube(Vec3 guide, Section... sections) {
        Vec3 across = guide;
        for (int i = 0; i < sections.length; i++) {
            Section s = sections[i];
            Vec3 before = sections[Math.max(i-1,0)].center();
            Vec3 after = sections[Math.min(i+1,sections.length-1)].center();
            Vec3 direction = after.subtract(before).normalize();
            if (Math.abs(direction.dot(across)) > .999) {
                across = Math.abs(direction.z) < .9 ? CAMERA : new Vec3(1,0,0);
            }
            Vec3 up = direction.cross(across).normalize();
            across = up.cross(direction);
            int row = (i & 1) * SIDES, prev = SIDES - row;
            for (int j = 0; j < SIDES; j++) {
                int index = row + j, offset = 3 * index;
                double u = s.width() * COS[j] * grip.unit(), v = s.height() * SIN[j] * grip.unit();
                positions[offset] = (float) (s.center().x + across.x*u + up.x*v);
                positions[offset+1] = (float) (s.center().y + across.y*u + up.y*v);
                positions[offset+2] = (float) (s.center().z + across.z*u + up.z*v);
                normals[offset] = (float) (across.x*COS[j] + up.x*SIN[j]);
                normals[offset+1] = (float) (across.y*COS[j] + up.y*SIN[j]);
                normals[offset+2] = (float) (across.z*COS[j] + up.z*SIN[j]);
                colors[index] = shade(avatar ? 0xffffff : s.rgb(), normals[offset+1], normals[offset+2]);
            }
            if (i == 0 || i == sections.length - 1) cap(row, i == 0);
            if (i == 0) continue;
            for (int j=0; j<SIDES; j++) {
                int k = (j+1) % SIDES;
                vertex(prev+j, .48f,.48f);
                vertex(prev+k, .52f,.48f);
                vertex(row+k, .52f,.52f);
                vertex(row+j, .48f,.52f);
            }
        }
    }

    private void cap(int row, boolean reverse) {
        for (int j = 1; j < SIDES - 1; j += 2) {
            vertex(row, .48f, .48f);
            vertex(row + j + (reverse ? 2 : 0), .52f, .48f);
            vertex(row + j + 1, .52f, .52f);
            vertex(row + j + (reverse ? 0 : 2), .48f, .52f);
        }
    }

    private static int shade(int rgb, float ny, float nz) {
        double amount = Math.clamp(.90 + .16 * ny + .09 * nz, .67, 1.08);
        return 0xff000000 | Math.min(255,(int)((rgb >> 16)*amount)) << 16
            | Math.min(255,(int)((rgb >> 8 & 255)*amount)) << 8 | Math.min(255,(int)((rgb & 255)*amount));
    }

    private void vertex(int i, float u, float v) {
        int offset = 3 * i;
        if (avatar) {
            u = (grip.right() ? 45.5f : 37.5f) / 64 + (u - .5f) * .15f;
            v = (grip.right() ? 30.5f : 62.5f) / 64 + (v - .5f) * .15f;
        }
        out.addVertex(view, positions[offset], positions[offset+1], positions[offset+2]).setColor(colors[i])
            .setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
            .setNormal(view, normals[offset], normals[offset+1], normals[offset+2]);
    }
}
