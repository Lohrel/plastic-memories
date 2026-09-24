package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.npc.ChestArea;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * The chest (ADR 017): two wedges, each a pentahedron with its flat base on the torso, a sloped top
 * and underside meeting in a front edge, and a triangle at each end. A model file can only hold boxes,
 * so the wedges are built here, once per baked model, into the empty "chest" bone.
 *
 * <p>The wedges are textured from the chest's own area (ChestArea): the torso's chest rows at twice
 * the resolution, filled from the torso unless a part draws it, so a bigger chest stays sharp. Each
 * corner reads the spot matching the torso point straight behind it. The jacket layer gets a second,
 * slightly larger pair with its own area, as the torso has its own layer.
 */
final class ChestShape {
    private static final float PIXEL = 1 / 16f;
    /** In model pixels: rows 1.5 to 5.5 of the torso, the front edge a little below the middle. */
    private static final float TOP = 22.5f;
    private static final float BOTTOM = 18.5f;
    private static final float EDGE = 19.75f;
    private static final float DEPTH = 2.0f;
    /** Each wedge spans one half of the torso, with a small gap between them. */
    private static final float INNER = 0.25f;
    private static final float OUTER = 3.75f;
    private static final float JACKET_INFLATE = 0.25f;

    private ChestShape() {
    }

    /** Adds the wedges if this baked model has an empty chest bone and a torso with both layers. */
    static void addTo(BakedGeoModel model) {
        GeoBone chest = model.getBone("chest").orElse(null);
        GeoBone body = model.getBone("body").orElse(null);
        if (chest == null || body == null || !chest.getCubes().isEmpty() || body.getCubes().size() < 2) {
            return;
        }
        Front skin = Front.of(body.getCubes().get(0), 0);
        Front jacket = Front.of(body.getCubes().get(1), 1);
        if (skin == null || jacket == null) {
            return;
        }
        for (float side : new float[] {-1, 1}) {
            chest.getCubes().add(wedge(skin, side, 0));
            chest.getCubes().add(wedge(jacket, side, JACKET_INFLATE));
        }
    }

    private static GeoCube wedge(Front front, float side, float inflate) {
        float a = side * (INNER - inflate) * PIXEL;
        float b = side * (OUTER + inflate) * PIXEL;
        float top = (TOP + inflate) * PIXEL;
        float bottom = (BOTTOM - inflate) * PIXEL;
        float edge = EDGE * PIXEL;
        float out = front.z + front.outward * (DEPTH + inflate) * PIXEL;
        // Which half of the chest area this wedge reads: the one its middle sits in.
        boolean secondHalf = front.column((a + b) / 2) >= 4;

        GeoVertex baseTopA = front.vertex(a, top, front.z, secondHalf);
        GeoVertex baseTopB = front.vertex(b, top, front.z, secondHalf);
        GeoVertex baseBottomA = front.vertex(a, bottom, front.z, secondHalf);
        GeoVertex baseBottomB = front.vertex(b, bottom, front.z, secondHalf);
        GeoVertex edgeA = front.vertex(a, edge, out, secondHalf);
        GeoVertex edgeB = front.vertex(b, edge, out, secondHalf);
        Vector3f middle = new Vector3f((a + b) / 2, (top + bottom) / 2, (front.z + out) / 2);

        GeoQuad[] faces = {
                face(middle, Direction.UP, baseTopA, baseTopB, edgeB, edgeA),
                face(middle, Direction.DOWN, edgeA, edgeB, baseBottomB, baseBottomA),
                // The ends are triangles: a quad with its last corner repeated.
                face(middle, Direction.WEST, baseTopA, edgeA, baseBottomA, baseBottomA),
                face(middle, Direction.EAST, baseTopB, baseBottomB, edgeB, edgeB),
        };
        // A non-zero size keeps GeckoLib from flipping normals it takes for a flat cube's.
        return new GeoCube(faces, Vec3.ZERO, Vec3.ZERO, new Vec3(1, 1, 1), 0, false);
    }

    /** A face whose normal points away from the wedge's middle, for the game's lighting. */
    private static GeoQuad face(Vector3f middle, Direction direction, GeoVertex... corners) {
        Vector3f first = corners[0].position();
        Vector3f normal = new Vector3f(corners[1].position()).sub(first)
                .cross(new Vector3f(corners[2].position()).sub(first));
        Vector3f centre = new Vector3f(first).add(corners[1].position()).add(corners[2].position()).div(3);
        if (normal.dot(centre.sub(middle)) < 0) {
            normal.negate();
        }
        return new GeoQuad(corners, normal.normalize(), direction);
    }

    /**
     * The torso's front face as baked: the plane it lies in, which way is outward, and where a point on
     * it falls on the torso's texture (in texture pixels across and down its front). Worked out from
     * the face itself, so it holds however GeckoLib orients axes.
     *
     * @param layer 0 for the torso, 1 for its jacket layer: which chest blocks to read
     */
    private record Front(float z, float outward, float x0, float u0, float uPerX, float y0, float v0, float vPerY,
                         float uLeft, float uWidth, float vTop, float vHeight, int layer) {
        static Front of(GeoCube torso, int layer) {
            for (GeoQuad quad : torso.quads()) {
                if (quad == null || quad.direction() != Direction.NORTH) {
                    continue;
                }
                GeoVertex[] corners = quad.vertices();
                GeoVertex minX = corners[0], maxX = corners[0], minY = corners[0], maxY = corners[0];
                for (GeoVertex corner : corners) {
                    minX = corner.position().x() < minX.position().x() ? corner : minX;
                    maxX = corner.position().x() > maxX.position().x() ? corner : maxX;
                    minY = corner.position().y() < minY.position().y() ? corner : minY;
                    maxY = corner.position().y() > maxY.position().y() ? corner : maxY;
                }
                float width = maxX.position().x() - minX.position().x();
                float height = maxY.position().y() - minY.position().y();
                float uSpan = Math.abs(maxX.texU() - minX.texU());
                float vSpan = Math.abs(maxY.texV() - minY.texV());
                if (width <= 0 || height <= 0 || uSpan <= 0 || vSpan <= 0) {
                    return null;
                }
                float outward = quad.normal().z() > 0 ? 1 : -1;
                return new Front(corners[0].position().z(), outward,
                        minX.position().x(), minX.texU(), (maxX.texU() - minX.texU()) / width,
                        minY.position().y(), minY.texV(), (maxY.texV() - minY.texV()) / height,
                        Math.min(minX.texU(), maxX.texU()), uSpan, Math.min(minY.texV(), maxY.texV()), vSpan, layer);
            }
            return null;
        }

        /** Where x falls across the torso's front, in its 8 texture columns. */
        float column(float x) {
            return 8 * (u0 + (x - x0) * uPerX - uLeft) / uWidth;
        }

        /** Where y falls down the torso's front, in its 12 texture rows. */
        float row(float y) {
            return 12 * (v0 + (y - y0) * vPerY - vTop) / vHeight;
        }

        /** A corner at (x, y, z), textured from the chest area at the spot matching the torso point (x, y). */
        GeoVertex vertex(float x, float y, float atZ, boolean secondHalf) {
            float across = Math.clamp(2 * column(x) - (secondHalf ? 8 : 0), 0f, 8f);
            float down = Math.clamp(2 * (row(y) - ChestArea.FIRST_ROW), 0f, 2 * ChestArea.ROWS);
            float blockTop = ChestArea.TOP + 16 * layer + (secondHalf ? 8 : 0);
            return new GeoVertex(new Vector3f(x, y, atZ),
                    (ChestArea.LEFT + across) / SkinLayout.SIZE, (blockTop + down) / SkinLayout.SIZE);
        }
    }
}
