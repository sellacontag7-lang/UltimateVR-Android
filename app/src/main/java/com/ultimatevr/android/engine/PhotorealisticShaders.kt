package com.ultimatevr.android.engine

/**
 * Photorealistic OpenGL ES 3.2 Shaders:
 * - ACES Filmic Tone Mapping + sRGB Gamma Correction (Eliminates flat/cartoon look)
 * - Spatial Glassmorphism with Schlick Fresnel Reflections & Micro-Grain
 * - Physically-Based Procedural 360° Environments (Architectural Studio, Orbital Earth, Alpine Dusk, Neo-City Rain)
 * - Soft Ambient Occlusion Drop Shadows for Floating Windows
 */
object PhotorealisticShaders {

    // 1. 360° Sphere / Skybox Vertex Shader
    const val ENV_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        uniform mat4 uViewProjMatrix;
        out vec3 vWorldDir;
        void main() {
            vWorldDir = aPosition;
            vec4 pos = uViewProjMatrix * vec4(aPosition, 1.0);
            gl_Position = pos.xyww;
        }
    """

    // 2. Photorealistic Procedural + Custom 360° Environment Fragment Shader
    const val ENV_FRAGMENT_SHADER = """#version 300 es
        #extension GL_OES_EGL_image_external_essl3 : require
        precision highp float;

        in vec3 vWorldDir;
        uniform int uEnvMode;
        // 0: Black OLED, 1: Architectural Penthouse, 2: Orbital Space & Earth,
        // 3: Alpine Mountain Dusk, 4: Future Rain Metropolis, 5: Custom 360 Photo, 6: Camera Passthrough
        uniform float uTime;
        uniform float uBrightness;
        uniform sampler2D uCustom360Tex;
        uniform samplerExternalOES uCameraTex;
        uniform vec2 uScreenResolution;

        out vec4 fragColor;

        // ACES Filmic Tone Mapping for photorealistic dynamic range
        vec3 acesFilm(vec3 x) {
            float a = 2.51;
            float b = 0.03;
            float c = 2.43;
            float d = 0.59;
            float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        float hash(vec3 p) {
            p = fract(p * 0.3183099 + 0.1);
            p *= 17.0;
            return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
        }

        float noise(vec3 x) {
            vec3 i = floor(x);
            vec3 f = fract(x);
            f = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(mix(hash(i + vec3(0,0,0)), hash(i + vec3(1,0,0)), f.x),
                    mix(hash(i + vec3(0,1,0)), hash(i + vec3(1,1,0)), f.x), f.y),
                mix(mix(hash(i + vec3(0,0,1)), hash(i + vec3(1,0,1)), f.x),
                    mix(hash(i + vec3(0,1,1)), hash(i + vec3(1,1,1)), f.x), f.y), f.z);
        }

        float fbm(vec3 p) {
            float v = 0.0;
            float a = 0.5;
            for (int i = 0; i < 5; i++) {
                v += a * noise(p);
                p = p * 2.03 + vec3(0.17, 0.31, 0.23);
                a *= 0.5;
            }
            return v;
        }

        // Mode 1: Luxury Architectural Penthouse / Studio with travertine floor & warm indirect lighting
        vec3 renderArchitecturalStudio(vec3 dir) {
            float horizon = dir.y;
            vec3 skyLow = vec3(0.85, 0.52, 0.32);   // Warm golden sunset horizon
            vec3 skyHigh = vec3(0.06, 0.11, 0.22);  // Deep twilight zenith
            vec3 col = mix(skyLow, skyHigh, pow(clamp(horizon, 0.0, 1.0), 0.55));

            // Distant city architectural silhouettes & warm window lights
            if (horizon > -0.08 && horizon < 0.14) {
                float angle = atan(dir.z, dir.x);
                float buildingH = fract(sin(floor(angle * 28.0)) * 43758.5453) * 0.12;
                if (horizon < buildingH - 0.03) {
                    vec3 bCol = vec3(0.03, 0.04, 0.06);
                    float winGrid = step(0.82, fract(angle * 280.0)) * step(0.75, fract(horizon * 180.0));
                    float lit = step(0.65, hash(vec3(floor(angle * 280.0), floor(horizon * 180.0), 1.0)));
                    bCol += vec3(1.0, 0.78, 0.45) * winGrid * lit * 1.4;
                    col = mix(col, bCol, 0.92);
                }
            }

            // Polished Travertine / Dark Marble Floor with Fresnel Sky Reflection
            if (horizon <= 0.0) {
                float dist = -1.4 / min(horizon, -0.001);
                vec2 floorUV = dir.xz * dist;
                float tile = smoothstep(0.02, 0.04, abs(fract(floorUV.x * 0.5) - 0.5)) *
                             smoothstep(0.02, 0.04, abs(fract(floorUV.y * 0.5) - 0.5));
                float marbleGrain = fbm(vec3(floorUV * 1.4, 0.5));
                vec3 albedo = mix(vec3(0.04, 0.045, 0.055), vec3(0.11, 0.10, 0.095), marbleGrain) * mix(0.6, 1.0, tile);

                // Fresnel specular reflection of twilight sky on floor
                float fresnel = pow(1.0 - abs(horizon), 4.0);
                vec3 reflDir = reflect(dir, normalize(vec3((marbleGrain - 0.5) * 0.04, 1.0, 0.0)));
                vec3 reflCol = mix(skyLow, skyHigh, clamp(reflDir.y, 0.0, 1.0));
                float fog = exp(-dist * 0.045);
                col = mix(skyLow * 0.35, mix(albedo, reflCol, fresnel * 0.55), fog);
            }
            return col;
        }

        // Mode 2: Photorealistic Orbital Space + Atmospheric Scattering Earth Limb
        vec3 renderOrbitalSpace(vec3 dir) {
            vec3 col = vec3(0.002, 0.003, 0.007);
            // Multi-scale realistic stars
            vec3 starCell = floor(dir * 320.0);
            float starRnd = hash(starCell);
            if (starRnd > 0.994) {
                float intensity = (starRnd - 0.994) * 260.0;
                vec3 starTint = mix(vec3(0.75, 0.85, 1.0), vec3(1.0, 0.88, 0.72), hash(starCell + 7.1));
                col += starTint * intensity;
            }
            // Subtle Milky Way volumetric dust band
            float band = exp(-pow((dir.y * 0.7 + dir.x * 0.5) * 3.5, 2.0));
            float dust = fbm(dir * 6.0);
            col += vec3(0.08, 0.11, 0.19) * band * dust * 0.85;

            // Curved Earth below horizon with Rayleigh blue atmosphere rim
            vec3 earthCenter = normalize(vec3(0.0, -1.35, -0.4));
            float earthAngle = dot(dir, earthCenter);
            if (earthAngle > 0.62) {
                float rim = smoothstep(0.62, 0.66, earthAngle);
                float surface = smoothstep(0.655, 0.675, earthAngle);
                float clouds = fbm(dir * 14.0 + vec3(uTime * 0.005, 0.0, 0.0));
                vec3 ocean = vec3(0.02, 0.14, 0.38);
                vec3 land = vec3(0.11, 0.18, 0.10);
                vec3 earthCol = mix(ocean, land, smoothstep(0.48, 0.56, fbm(dir * 8.0)));
                earthCol = mix(earthCol, vec3(0.95, 0.97, 1.0), smoothstep(0.45, 0.75, clouds));
                // Sunlight terminator
                float sunLight = smoothstep(-0.2, 0.6, dot(dir, normalize(vec3(0.7, 0.3, -0.5))));
                earthCol *= (0.04 + 1.25 * sunLight);
                vec3 atmoGlow = vec3(0.22, 0.58, 1.0) * (1.0 - surface) * 2.4 * sunLight;
                col = mix(col, earthCol, surface) + atmoGlow * rim;
            }
            return col;
        }

        // Mode 3: Alpine Mountain & Forest Dusk with Aerial Perspective
        vec3 renderAlpineDusk(vec3 dir) {
            vec3 sunDir = normalize(vec3(-0.55, 0.18, -0.81));
            float sunAmt = max(dot(dir, sunDir), 0.0);
            vec3 sky = mix(vec3(0.78, 0.45, 0.28), vec3(0.07, 0.14, 0.28), pow(clamp(dir.y, 0.0, 1.0), 0.5));
            sky += vec3(1.0, 0.75, 0.45) * pow(sunAmt, 16.0) * 0.9;
            sky += vec3(1.0, 0.92, 0.80) * pow(sunAmt, 220.0) * 2.5;

            float az = atan(dir.z, dir.x);
            float ridge1 = 0.04 + 0.11 * fbm(vec3(az * 3.2, 1.0, 0.0));
            float ridge2 = -0.02 + 0.09 * fbm(vec3(az * 6.5, 4.2, 0.0));

            vec3 col = sky;
            if (dir.y < ridge1) {
                col = mix(vec3(0.14, 0.18, 0.26), sky, 0.45); // Distant misty peak
            }
            if (dir.y < ridge2) {
                float snow = smoothstep(0.03, 0.06, dir.y);
                vec3 pine = vec3(0.03, 0.06, 0.04);
                col = mix(pine, vec3(0.45, 0.50, 0.58), snow * 0.6);
            }
            return col;
        }

        // Mode 4: Futuristic Rain Metropolis (Photorealistic Wet Reflections)
        vec3 renderFutureCity(vec3 dir) {
            vec3 col = mix(vec3(0.05, 0.08, 0.14), vec3(0.01, 0.015, 0.03), clamp(dir.y * 2.0, 0.0, 1.0));
            float angle = atan(dir.z, dir.x);
            float towerH = 0.05 + 0.28 * fract(sin(floor(angle * 18.0)) * 9182.13);
            if (dir.y > -0.02 && dir.y < towerH) {
                vec3 glassFacade = vec3(0.02, 0.03, 0.05);
                float strip = step(0.92, fract(angle * 90.0));
                vec3 accent = mix(vec3(0.0, 0.75, 1.0), vec3(1.0, 0.35, 0.15), hash(vec3(floor(angle * 18.0), 2.0, 0.0)));
                col = glassFacade + accent * strip * 0.9;
            }
            if (dir.y <= 0.0) {
                float dist = -1.5 / min(dir.y, -0.001);
                vec2 uv = dir.xz * dist;
                float puddle = fbm(vec3(uv * 2.2, 0.0));
                vec3 refl = renderFutureCity(vec3(dir.x, -dir.y, dir.z)) * 0.55;
                col = mix(vec3(0.015, 0.018, 0.024), refl, smoothstep(0.35, 0.65, puddle)) * exp(-dist * 0.05);
            }
            return col;
        }

        void main() {
            vec3 dir = normalize(vWorldDir);
            vec3 color = vec3(0.0);

            if (uEnvMode == 0) {
                // Pure OLED Black Screen Mode
                color = vec3(0.0);
            } else if (uEnvMode == 1) {
                color = renderArchitecturalStudio(dir);
            } else if (uEnvMode == 2) {
                color = renderOrbitalSpace(dir);
            } else if (uEnvMode == 3) {
                color = renderAlpineDusk(dir);
            } else if (uEnvMode == 4) {
                color = renderFutureCity(dir);
            } else if (uEnvMode == 5) {
                // User Custom 360 Equirectangular Photo
                vec2 eqUV = vec2(atan(dir.z, dir.x) / (2.0 * 3.14159265) + 0.5, asin(clamp(dir.y, -1.0, 1.0)) / 3.14159265 + 0.5);
                color = texture(uCustom360Tex, vec2(eqUV.x, 1.0 - eqUV.y)).rgb;
            } else if (uEnvMode == 6) {
                // Real-time Camera Passthrough
                vec2 screenUV = gl_FragCoord.xy / max(uScreenResolution, vec2(1.0));
                color = texture(uCameraTex, vec2(screenUV.x, 1.0 - screenUV.y)).rgb;
            }

            if (uEnvMode != 0) {
                color *= uBrightness;
                color = acesFilm(color);
                color = pow(color, vec3(1.0 / 2.2)); // Linear to sRGB
            }

            fragColor = vec4(color, 1.0);
        }
    """

    // 3. Spatial Window Vertex Shader
    const val WINDOW_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec2 aTexCoord;

        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;

        out vec2 vTexCoord;
        out vec3 vWorldPos;

        void main() {
            vTexCoord = aTexCoord;
            vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
            vWorldPos = worldPos.xyz;
            gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
        }
    """

    // 4. Photorealistic Spatial Glassmorphism Window Fragment Shader
    // Features: Rounded Bezel, Frosted Glass Rim, Schlick Fresnel Specular Edge, Soft Ambient Drop Shadow
    const val WINDOW_FRAGMENT_SHADER = """#version 300 es
        #extension GL_OES_EGL_image_external_essl3 : require
        precision highp float;

        in vec2 vTexCoord;
        in vec3 vWorldPos;

        uniform samplerExternalOES uWebTexture;
        uniform float uAlpha;
        uniform float uIsHovered;
        uniform vec3 uCameraPos;

        out vec4 fragColor;

        // Signed Distance Field for sleek visionOS-style rounded rectangle
        float sdRoundedBox(vec2 p, vec2 b, float r) {
            vec2 q = abs(p) - b + r;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        void main() {
            // Map UV [0..1] to centered [-0.5..0.5]
            vec2 centered = vTexCoord - 0.5;
            float dist = sdRoundedBox(centered, vec2(0.47, 0.47), 0.032);

            // Soft Ambient Occlusion Drop Shadow outside the glass card
            if (dist > 0.0) {
                float shadow = exp(-dist * 75.0) * 0.52 * uAlpha;
                if (shadow < 0.005) discard;
                fragColor = vec4(0.01, 0.015, 0.025, shadow);
                return;
            }

            // Sample real WebView content inside the panel
            vec4 webCol = texture(uWebTexture, vTexCoord);

            // Physical Glass Edge Rim & Schlick Fresnel Specular Reflection
            vec3 viewDir = normalize(uCameraPos - vWorldPos);
            float fresnel = pow(1.0 - max(dot(viewDir, vec3(0.0, 0.0, 1.0)), 0.0), 3.0);
            float rimMask = smoothstep(-0.014, -0.001, dist);

            vec3 glassRimColor = mix(vec3(0.75, 0.85, 0.98), vec3(0.35, 0.85, 1.0), uIsHovered);
            float rimHighlight = rimMask * (0.38 + 0.45 * fresnel + 0.35 * uIsHovered);

            // Subtle translucent dark glass backing for transparent web areas
            vec3 finalRgb = mix(vec3(0.05, 0.06, 0.09), webCol.rgb, webCol.a);
            finalRgb = mix(finalRgb, glassRimColor, rimHighlight);

            fragColor = vec4(finalRgb, uAlpha * 0.98);
        }
    """
}
