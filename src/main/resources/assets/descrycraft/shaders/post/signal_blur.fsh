#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform BlurConfig {
    vec4 Parameters;
    vec4 Link;
    vec4 Lens;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void signalPass() {
    if (Link.w < -4.5) {
        fragColor = texture(InSampler, texCoord * Parameters.x + Parameters.yz);
        return;
    }
    vec2 sampleUV = texCoord;
    if (Link.w < -2.5) {
        // Preserve the other lenses in the rolling panorama. Never retain a prior session.
        fragColor = vec4(0.025, 0.045, 0.065, 1.0);
        if (texCoord.x < Link.x || texCoord.x >= Link.y) {
            if (Link.z < 0.5) discard;
            return;
        }
        sampleUV = (texCoord - 0.5) * Parameters.xw + Parameters.yz + 0.5;
        if (any(greaterThan(abs(sampleUV - 0.5), vec2(0.5)))) return;
        if (Link.w < -3.5) {
            fragColor = texture(InSampler, sampleUV);
            return;
        }
    }
    // Thermal viewer. The living-entity pass has already applied the red overlay and depth test.
    if (Link.w < -1.5) {
        vec3 src = texture(InSampler, sampleUV).rgb;
        float lum = dot(src, vec3(0.25, 0.60, 0.15));
        float d = texture(DepthSampler, sampleUV).r;
        float warmth = smoothstep(0.13, 0.26, src.r) * (1.0 - smoothstep(0.02, 0.12, max(src.g, src.b)));
        vec3 cold = mix(vec3(0.011, 0.023, 0.08), vec3(0.19, 0.34, 0.51),
                        clamp(lum * 0.72 + min(0.30, d * 21.0), 0.0, 1.0));
        vec3 hot = mix(vec3(0.98, 0.14, 0.01), vec3(1.0, 0.97, 0.76), smoothstep(0.22, 0.85, src.r));
        fragColor = vec4(mix(cold, hot, warmth), 1.0);
        return;
    }
    if (Link.w < 0.0) {
        fragColor = texture(InSampler, texCoord);
        return;
    }
    if (Link.w > 0.0) {
        // Two horizontal sweeps per picture, one for each row parity. Discard retains history.
        float row = floor(gl_FragCoord.y);
        float field = mod(row, 2.0);
        float age = mod(Link.x - texCoord.x - field, 2.0);
        if (age >= Link.y) discard;
        vec2 pixel = 1.0 / vec2(textureSize(InSampler, 0));
        float ripple = sin(row * 0.065 + Link.x * 3.141593) * (field * 2.0 - 1.0);
        vec2 uv = texCoord + vec2(2.0 * pixel.x * ripple * Link.w, 0.0);
        vec3 levels = floor(mix(vec3(255.0), vec3(7.0, 7.0, 3.0), 1.0 - pow(1.0 - Link.w, 2.0)));
        fragColor = vec4(round(texture(InSampler, uv).rgb * levels) / levels, 1.0);
        return;
    }
    float radial = Parameters.w;
    if (radial > 0.001) {
        vec2 delta = texCoord - vec2(0.5);
        vec4 sum = vec4(0.0);
        for (int i = 0; i < 10; i++) {
            float t = float(i) / 9.0;
            vec2 uv = vec2(0.5) + delta * (1.0 + radial * 0.18 * t);
            sum += texture(InSampler, clamp(uv, vec2(0.0), vec2(1.0)));
        }
        fragColor = sum / 10.0;
        return;
    }
    // Final pass only. Hold the same damaged rows for two game ticks.
    if (Link.x >= 0.12 || Link.z > 0.0) {
        float loss = Link.x;
        float row = floor(texCoord.y * 78.0);
        float seed = floor(Link.y * 0.5);
        float noise = fract(sin(row * 12.9898 + seed * 3.31) * 43758.5453);
        float tear = smoothstep(0.35, 0.95, loss) * step(0.84, noise);
        vec2 uv = texCoord + vec2((noise - 0.92) * 0.72 * tear, 0.0);
        vec2 offset = vec2(loss * loss * 0.003, 0.0);
        vec3 color = texture(InSampler, uv).rgb;
        color.r = texture(InSampler, uv + offset).r;
        color.b = texture(InSampler, uv - offset).b;
        color = mix(color, texture(InSampler, uv - offset * 5.0).rgb, tear * 0.30);
        if (Link.z > 0.0) {
            float mono = smoothstep(0.0, 0.65, Link.z);
            float luminance = dot(color, vec3(0.299, 0.587, 0.114));
            color = mix(color, vec3(luminance), mono);
            // CRT raster and coarse phosphor grain. No moving grain with link effects disabled.
            vec2 cell = floor(gl_FragCoord.xy * 0.5);
            float speckle = fract(52.982 * fract(dot(cell, vec2(0.06711, 0.00584)) + seed * 0.013));
            float scanline = 0.5 + 0.5 * cos(gl_FragCoord.y * 2.0944);
            color *= 1.0 - 0.23 * Link.z * scanline;
            color += vec3((speckle - 0.5) * loss * 0.38);
        }
        float fade = smoothstep(0.83, 1.0, loss) * smoothstep(0.70, 1.0, cos(Link.y * 0.24));
        fragColor = vec4(color * (1.0 - 0.88 * fade), 1.0);
        return;
    }
    int radius = int(round(Parameters.x));
    vec2 stepUv = Parameters.yz / vec2(textureSize(InSampler, 0));
    vec4 sum = vec4(0.0);
    for (int i = -radius; i <= radius; i++) {
        sum += texture(InSampler, clamp(texCoord + stepUv * float(i), vec2(0.0), vec2(1.0)));
    }
    fragColor = sum / float(radius * 2 + 1);
}

void main() {
    signalPass();
    if (Lens.x <= 0.0) return;
    // 26.3 uses reversed depth (1 at the near plane, 0 at the far plane).
    float depth = texture(DepthSampler, texCoord).r;
    float z = Lens.x * Lens.y / mix(Lens.x, Lens.y, depth);
    float distanceToLens = z * length(vec3((texCoord * 2.0 - 1.0) * Lens.zw, 1.0));
    float luminance = dot(fragColor.rgb, vec3(0.299, 0.587, 0.114));
    // Three distant luminance levels. Nearby color fades out as before.
    float l = clamp(luminance, 0.0, 1.0);
    float bands = (step(0.33, l) + step(0.67, l)) * 0.5;
    float gray = 0.14 + 0.23 * mix(l, bands, smoothstep(4.0, 6.0, distanceToLens));
    fragColor.rgb = mix(fragColor.rgb, vec3(gray), smoothstep(3.0, 6.0, distanceToLens));
}
