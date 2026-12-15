shader_type spatial;
render_mode cull_disabled, unshaded;

uniform float seconds = 0.0;
#include "foliage.gdshaderinc"
void vertex() {
    float kind = floor(COLOR.a * 255.0 + .5);
    VERTEX += wind_offset((MODEL_MATRIX * vec4(VERTEX,1.0)).xyz,kind,seconds);
}
