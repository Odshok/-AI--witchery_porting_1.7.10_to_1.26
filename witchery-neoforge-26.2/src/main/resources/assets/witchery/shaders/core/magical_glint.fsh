#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 pattern = texture(Sampler0, texCoord0);
    if (pattern.a < 0.1) {
        discard;
    }
    float intensity = max(pattern.r, max(pattern.g, pattern.b));
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(vec3(TINT_R, TINT_G, TINT_B) * intensity * GlintAlpha * (1.0 - fog), pattern.a);
}
