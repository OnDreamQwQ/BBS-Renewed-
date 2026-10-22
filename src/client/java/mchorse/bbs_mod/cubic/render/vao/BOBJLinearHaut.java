package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.BOBJArmature;
import org.joml.Matrix4f;

/**
 * Lineares Skinning ueber bis zu vier Knochengewichte je Ecke (wie im MIT-Original).
 * Liefert dieselbe Matrixpalette fuer den CPU-Weg und den GPU-Shader (3 Zeilen je Matrix).
 */
public final class BOBJLinearHaut
{
    private final float[] weights;
    private final int[] bones;
    private final int count;
    private final float[] rows;
    private Matrix4f[] matrices;

    private BOBJLinearHaut(BOBJArmature armature, float[] weights, int[] bones, int count)
    {
        this.weights = weights;
        this.bones = bones;
        this.count = count;
        this.rows = new float[armature.matrices.length * 12];
    }

    public static BOBJLinearHaut erstellen(BOBJArmature armature, float[] positions, float[] weights, int[] bones, int count)
    {
        return new BOBJLinearHaut(armature, weights, bones, count);
    }

    public int matrixCount()
    {
        return this.rows.length / 12;
    }

    public float[] matrixRows()
    {
        return this.rows;
    }

    /** Acht Einfluesse je Ecke fuer den Shader; die hinteren vier bleiben leer */
    public void vertexInfluences(int[] indices, float[] out)
    {
        int matrices = this.matrixCount();

        for (int v = 0; v < this.count; v++)
        {
            for (int k = 0; k < 4; k++)
            {
                int bone = this.bones[v * 4 + k];
                float weight = this.weights[v * 4 + k];
                boolean gueltig = bone >= 0 && bone < matrices && weight > 0F;

                indices[v * 8 + k] = gueltig ? bone : 0;
                out[v * 8 + k] = gueltig ? weight : 0F;
                indices[v * 8 + 4 + k] = 0;
                out[v * 8 + 4 + k] = 0F;
            }
        }
    }

    /** Matrizen fuer den CPU-Weg und die Zeilen fuer den Shader */
    public void aktualisieren(Matrix4f[] matrices)
    {
        this.matrices = matrices;
        this.aktualisierenMatrizen(matrices);
    }

    /** Nur die Zeilen fuer den Shader */
    public void aktualisierenMatrizen(Matrix4f[] matrices)
    {
        int n = Math.min(matrices.length, this.matrixCount());

        for (int i = 0; i < n; i++)
        {
            Matrix4f m = matrices[i];
            int o = i * 12;

            this.rows[o] = m.m00(); this.rows[o + 1] = m.m10(); this.rows[o + 2] = m.m20(); this.rows[o + 3] = m.m30();
            this.rows[o + 4] = m.m01(); this.rows[o + 5] = m.m11(); this.rows[o + 6] = m.m21(); this.rows[o + 7] = m.m31();
            this.rows[o + 8] = m.m02(); this.rows[o + 9] = m.m12(); this.rows[o + 10] = m.m22(); this.rows[o + 11] = m.m32();
        }
    }

    /** Eine Ecke haeuten: Summe der gewichteten Knochenmatrizen, geteilt durch die Gewichtssumme */
    public void vertex(float[] pos, float[] norm, int i, float[] outPos, float[] outNorm)
    {
        float x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
        float nx = norm[i * 3], ny = norm[i * 3 + 1], nz = norm[i * 3 + 2];
        float px = 0F, py = 0F, pz = 0F, qx = 0F, qy = 0F, qz = 0F, summe = 0F;

        for (int k = 0; k < 4; k++)
        {
            float w = this.weights[i * 4 + k];
            int bone = this.bones[i * 4 + k];

            if (w <= 0F || bone < 0 || this.matrices == null || bone >= this.matrices.length)
            {
                continue;
            }

            Matrix4f m = this.matrices[bone];

            px += (m.m00() * x + m.m10() * y + m.m20() * z + m.m30()) * w;
            py += (m.m01() * x + m.m11() * y + m.m21() * z + m.m31()) * w;
            pz += (m.m02() * x + m.m12() * y + m.m22() * z + m.m32()) * w;
            qx += (m.m00() * nx + m.m10() * ny + m.m20() * nz) * w;
            qy += (m.m01() * nx + m.m11() * ny + m.m21() * nz) * w;
            qz += (m.m02() * nx + m.m12() * ny + m.m22() * nz) * w;
            summe += w;
        }

        if (summe <= 0F)
        {
            px = x; py = y; pz = z; qx = nx; qy = ny; qz = nz; summe = 1F;
        }

        outPos[i * 3] = px / summe;
        outPos[i * 3 + 1] = py / summe;
        outPos[i * 3 + 2] = pz / summe;
        outNorm[i * 3] = qx;
        outNorm[i * 3 + 1] = qy;
        outNorm[i * 3 + 2] = qz;
    }
}
