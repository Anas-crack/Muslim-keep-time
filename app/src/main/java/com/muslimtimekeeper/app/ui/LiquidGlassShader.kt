package com.muslimtimekeeper.app.ui

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Real GPU AGSL (Android Graphics Shading Language / SkSL) Shaders for iOS 26 Liquid Glass.
 * Runs directly on the mobile GPU at 60/120fps on Android 13+ (API 33+) with automatic Canvas fallback on older Android.
 */
object LiquidGlassShader {

    private const val DROPLET_AGSL = """
        uniform float2 uCenter;
        uniform float2 uHalfSize;
        uniform float uCorner;
        uniform float uDarkMode;
        uniform float2 uFinger;
        uniform float uFingerActive;

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r, r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord - uCenter;
            float d = sdRoundBox(p, uHalfSize, uCorner);
            if (d > 2.5) {
                return half4(0.0);
            }

            // Anti-aliased droplet mask
            float mask = smoothstep(1.4, -1.0, d);

            // Normalized coordinates inside the droplet (-1..+1) for real 3D convex dome normals
            float2 normP = p / max(uHalfSize, float2(1.0, 1.0));
            float radial = clamp(length(normP), 0.0, 1.0);
            float z = sqrt(max(0.001, 1.0 - radial * radial * 0.88));
            float3 normal = normalize(float3(normP.x * 0.85, normP.y * 0.85, z));

            // Fresnel reflection: crystal-clear transparent center, luminous glistening rim!
            float fresnel = pow(1.0 - clamp(normal.z, 0.0, 1.0), 2.6);

            // Subtle chromatic prism dispersion along curved left/right glass edges
            float edgeZone = smoothstep(-6.0, -0.5, d) * mask;
            float prismR = smoothstep(-5.0, -0.8, d) * clamp(-normP.x * 0.5 + 0.5, 0.0, 1.0);
            float prismB = smoothstep(-5.0, -0.8, d) * clamp(normP.x * 0.5 + 0.5, 0.0, 1.0);
            float3 prismColor = float3(
                0.78 + 0.22 * prismR,
                0.93,
                0.96 + 0.04 * prismB
            );

            // Top-left Phong specular morning-dew glint
            float3 lightDir = normalize(float3(-0.42, -0.78, 0.65));
            float3 viewDir = float3(0.0, 0.0, 1.0);
            float3 halfVec = normalize(lightDir + viewDir);
            float spec = pow(max(dot(normal, halfVec), 0.0), 34.0);
            float sharpGlint = pow(max(dot(normal, halfVec), 0.0), 120.0);

            // Bottom caustic light focus (refracted light pooling at lower curve)
            float caustic = smoothstep(0.35, 0.96, normP.y) * smoothstep(0.95, 0.2, abs(normP.x)) * 0.55;

            // Optional finger-tracking specular glow
            float fDist = length(fragCoord - uFinger);
            float fGlow = uFingerActive * exp(-fDist * 0.028) * 0.28;

            // Combine into ultra-pure crystal water (transparent center, bright specular & Fresnel rim!)
            float baseAlpha = mix(0.04, 0.42, fresnel) + edgeZone * 0.34 + spec * 0.52 + caustic * 0.32 + fGlow;
            if (uDarkMode < 0.5) {
                baseAlpha = clamp(baseAlpha * 1.15, 0.0, 0.88);
            } else {
                baseAlpha = clamp(baseAlpha, 0.0, 0.85);
            }

            float3 col = prismColor * (0.85 + 0.15 * fresnel)
                       + float3(1.0, 1.0, 1.0) * (spec * 0.85 + sharpGlint * 1.4 + fGlow)
                       + float3(0.72, 0.92, 1.0) * caustic;
            col = clamp(col, 0.0, 1.0);

            float a = baseAlpha * mask;
            return half4(col * a, a);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createDropletShader(): RuntimeShader? {
        return try {
            RuntimeShader(DROPLET_AGSL)
        } catch (_: Throwable) {
            null
        }
    }

    fun applyDropletShader(
        paint: Paint,
        shaderObj: Any?,
        cx: Float,
        cy: Float,
        halfW: Float,
        halfH: Float,
        corner: Float,
        isDarkMode: Boolean,
        fingerX: Float,
        fingerY: Float,
        fingerDown: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val rs = shaderObj as? RuntimeShader ?: return false
        return try {
            rs.setFloatUniform("uCenter", cx, cy)
            rs.setFloatUniform("uHalfSize", halfW, halfH)
            rs.setFloatUniform("uCorner", corner)
            rs.setFloatUniform("uDarkMode", if (isDarkMode) 1f else 0f)
            rs.setFloatUniform("uFinger", fingerX, fingerY)
            rs.setFloatUniform("uFingerActive", if (fingerDown) 1f else 0f)
            paint.shader = rs
            true
        } catch (_: Throwable) {
            false
        }
    }
}
