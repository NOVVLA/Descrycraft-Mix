#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    float weight = exp(-3.5 * dot(texCoord0, texCoord0));
    fragColor = vec4(vertexColor.rgb, vertexColor.a * weight);
}
