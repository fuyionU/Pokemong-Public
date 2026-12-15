## Centre (in 1672×941 map pixels), horizontal span, slope of the weft.
## A closed Catmull–Rom spline keeps both position and velocity at the seam.
extends RefCounted

const CLOCK := Vector2(641, 351)
const BEAT := 8.0
const KEYS := [
	Vector4(299, 239, 468, .16),  # west: white dragon and the winding pass
	Vector4(543, 264, 617, .075), # mill and upper railway
	Vector4(837, 177, 394, -.05), # twin spires
	Vector4(1177, 328, 615, -.16), # arena and flower garden
	Vector4(1381, 494, 430, -.09), # eastern museum, shore
	Vector4(1180, 651, 575, .07), # suspension bridge
	Vector4(833, 683, 598, .105), # southern harbour
	Vector4(569, 465, 553, .16),  # station, waterwheel
	Vector4(312, 449, 464, .10),  # forest and red bridge
]
const LOOP := BEAT * 9

static func at(seconds:float) -> Vector4:
	var t := fposmod(seconds, LOOP) / BEAT
	var i := floori(t)
	var u := t-i
	var a:Vector4 = KEYS[i-1]
	var b:Vector4 = KEYS[i]
	var c:Vector4 = KEYS[(i+1)%KEYS.size()]
	var d:Vector4 = KEYS[(i+2)%KEYS.size()]
	return b + .5*u*((c-a) + u*((2.*a-5.*b+4.*c-d) + u*(3.*(b-c)+d-a)))

static func glide(u:float) -> float:
	u=clampf(u,0.,1.)
	return u*u*u*(10.+u*(6.*u-15.))

var start := 0.
var duration := 0.
var lift := 0.

func depart(seconds:float):
	start=seconds
	var origin:=at(start)
	var distance:=Vector2(origin.x,origin.y).distance_to(CLOCK)
	duration=1.85+minf(1.4,distance/595.)
	lift=minf(136.,distance*.22)

func approaching(elapsed:float) -> Vector4:
	# Continue along the original tangent, then brake during the banking turn.
	var drift:=at(start+.62*(1.-exp(-elapsed/.62)))
	var t:=elapsed/duration
	var dest:=glide(t/.89)
	var frame:=drift.lerp(Vector4(CLOCK.x,CLOCK.y,260.,.03),dest)
	# Pull up on longer trips, then accelerate into the face of the clock.
	frame.z=lerpf(drift.z,308.,glide(t/.85))+lift*pow(sin(PI*clampf(t/.86,0.,1.)),2.)
	frame.z=lerpf(frame.z,65.,glide((t-.59)/.57))
	frame.w*=1.-glide((t-.61)/.42)
	return frame
