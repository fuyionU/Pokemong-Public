@tool
## One local day lasts 12 real minutes. Game time is independent of frame count.
extends RefCounted

const DAY_SECONDS := 720.0
const NAMES := ["清晨", "正午", "黄昏", "入夜", "深夜"]
const PRESETS := [6.25, 12.0, 17.75, 19.5, 23.5]
const RATES := [1.0, 12.0, 30.0, 60.0]

# Time, key, ambient, mist, key energy, fill, lamp dimmer, fog, exposure.
# Last sample matches the first, including the colour of distant mist.
const KEYS := [
	[0.00, "78beff", "8177c6", "5683c5", 1.52, .36, 1.00, .70, 1.14],
	[3.80, "7bbaff", "8178bf", "5c9ddb", 1.40, .36, 1.00, .71, 1.14],
	[4.90, "bbbcff", "958dc4", "a2a2dd", .91, .47, .91, .75, 1.14],
	[5.65, "ffb67f", "c6a9df", "c1acd1", 2.08, .62, .55, .81, 1.13],
	[6.65, "ffd79e", "bed0ec", "c1d0d5", 3.71, .65, .08, .79, 1.09],
	[8.50, "ffdfad", "b3cfe8", "d9e4e1", 4.21, .70, .00, .66, 1.03],
	[12.0, "fff0cc", "aecdec", "acd6ec", 4.05, .71, .00, .55, 1.02],
	[15.0, "ffe5b5", "b5c9e8", "e9dbca", 4.41, .66, .00, .57, 1.02],
	[16.8, "ffc181", "c1b7d7", "ffc49a", 4.63, .63, .06, .64, 1.06],
	[17.9, "ff995c", "b49bce", "f69a87", 3.43, .58, .55, .69, 1.12],
	[18.7, "ff9a85", "9b8bd0", "c680aa", 1.51, .52, .85, .74, 1.17],
	[19.5, "98bfff", "9783e4", "8974bc", 1.12, .45, .99, .70, 1.19],
	[21.0, "7abaff", "8278d4", "559acd", 1.63, .38, 1.00, .68, 1.14],
	[24.0, "78beff", "8177c6", "5683c5", 1.52, .36, 1.00, .70, 1.14]
]
var elapsed := PRESETS[3] * 30.0
var rate_index := 0
var paused := false
var days := 0
var hour: float:
	get: return elapsed * 24.0 / DAY_SECONDS
var phase: int:
	get:
		if hour < 5.0 or hour >= 21.0: return 4
		if hour < 10.0: return 0
		if hour < 16.25: return 1
		if hour < 18.75: return 2
		return 3

func advance(real_seconds: float) -> void:
	if paused: return
	var total: float = elapsed + maxf(0.0, real_seconds) * RATES[rate_index]
	days += floori(total / DAY_SECONDS)
	elapsed = fposmod(total, DAY_SECONDS)

func seek(hours: float) -> void:
	elapsed = fposmod(hours, 24.0) * DAY_SECONDS / 24.0

func label() -> String:
	var minutes := floori(hour * 60.0 + .000001) % 1440
	return "%02d:%02d" % [minutes / 60, minutes % 60]

func sample() -> Dictionary:
	var k := 0
	while k < KEYS.size()-2 and hour >= KEYS[k+1][0]: k += 1
	var a: Array = KEYS[k]
	var b: Array = KEYS[k+1]
	var u := smoothstep(a[0], b[0], hour)
	var theta := (hour-6.) * TAU / 24.
	# Low grazing sun in the east & west, high noon and a cool back rim at night.
	var night := 1.-smoothstep(4.95,5.8,hour) + smoothstep(18.42,19.65,hour)
	var direct := Vector3(cos(theta), .26+1.41*maxf(0.,sin(theta)), .57)
	var moon := Vector3(-.51*cos(theta), .84, -1.0)
	return {
		"key":Color(a[1]).lerp(Color(b[1]),u),
		"ambient":Color(a[2]).lerp(Color(b[2]),u),
		"fog":Color(a[3]).lerp(Color(b[3]),u),
		"energy":lerpf(a[4],b[4],u),
		"fill":lerpf(a[5],b[5],u),
		"lit":lerpf(a[6],b[6],u),
		"density":lerpf(a[7],b[7],u),
		"exposure":lerpf(a[8],b[8],u),
		"direction":direct.lerp(moon,night).normalized(),
		"moon":night
	}

# Read the monotonic OS clock. Fixed-frame recording calls advance() with its
# output timestep instead, so rendering speed cannot change the recorded day.
var last_tick_usec := -1
func realtime(now_usec:int) -> void:
	if last_tick_usec>=0: advance(float(now_usec-last_tick_usec)/1000000.)
	last_tick_usec=now_usec
