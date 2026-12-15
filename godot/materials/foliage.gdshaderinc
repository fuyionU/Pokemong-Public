// Use exactly the same leaf positions for the colour and depth passes.
vec3 wind_offset(vec3 world_position, float kind, float time_s) {
    if (kind != 8.0 && kind != 9.0) return vec3(0.);
    float gust = sin(world_position.x*1.4+world_position.z*.85+time_s*1.64)
               + .51*sin(world_position.z*3.4-time_s*2.81);
    return vec3(gust*(kind==8.0 ? .016 : .009), 0., sin(world_position.y*3.4+time_s)*.009);
}
