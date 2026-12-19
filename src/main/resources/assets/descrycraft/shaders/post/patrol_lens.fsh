#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(std140) uniform LensConfig {
    vec4 Screen;
    vec4 State;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    if (State.x > 0.5) {
        vec2 uv = (texCoord - 0.5) * vec2(Screen.y / Screen.x, 1.0) / Screen.w;
        fragColor = texture(InSampler, uv + 0.5);
        return;
    }
    vec2 pixels = (texCoord - 0.5) * Screen.xy;
    vec2 disk = pixels / (0.5 * Screen.y * Screen.z);
    float r = length(disk);
    if (r > 1.12) discard;
    vec3 scene = texture(InSampler, 0.5 + disk * 0.5).rgb;
    vec3 steel = vec3(0.105, 0.126, 0.142) + 0.042 * disk.y;
    vec3 ring = mix(vec3(0.69, 0.51, 0.27), vec3(1.0, 0.16, 0.09), State.y);
    vec3 surface = mix(scene, vec3(0.022, 0.035, 0.043), smoothstep(0.7, 1.0, r) * 0.68);
    float crosshair = min(abs(pixels.x), abs(pixels.y));
    if (State.w < 0.5) surface = mix(surface, vec3(0.02), 1.0 - smoothstep(0.45, 1.15, crosshair));
    surface = mix(surface, steel, smoothstep(0.982, 0.995, r));
    surface = mix(surface, ring, smoothstep(1.01, 1.02, r) * (1.0 - smoothstep(1.045, 1.055, r)));
    fragColor = vec4(surface, 1.0);
}
