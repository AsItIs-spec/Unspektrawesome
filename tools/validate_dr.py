import math
import sys

PRESETS = [100, 125, 150, 175, 200, 250, 300, 350, 400, 500, 600, 700, 800, 1200, 1600]
KNEE = 0.5
WHITE = 1.0
EPSILON = 1e-9
V2_TRANSITION_STOPS = 0.5


def gain_from_percent(percent):
    return percent / 100.0


def stops_from_percent(percent):
    return math.log2(gain_from_percent(percent))


def shoulder_coefficient(gain, knee=KNEE, white=WHITE):
    if gain <= 1.0:
        return 0.0
    return 1.0 / (white - knee) - 1.0 / (gain * white - knee)


def shoulder(recovered, gain, knee=KNEE, white=WHITE):
    if gain <= 1.0 or recovered <= knee:
        return recovered
    coefficient = shoulder_coefficient(gain, knee, white)
    delta = recovered - knee
    return knee + delta / (1.0 + coefficient * delta)


def classic_dr(protected, gain, knee=KNEE, white=WHITE):
    return shoulder(protected * gain, gain, knee, white)


def film_native(protected, gain):
    return protected * gain


def classic_v2(y, g, k=KNEE, w=WHITE, T=V2_TRANSITION_STOPS):
    """Reference Classic DR V2. y is already recovery-gain adjusted."""
    if g <= 1.0 or y <= k:
        return y
    s = math.log2(y / k)
    L = math.log2(g * w / k)
    B = math.log2(w / k)
    q = (B - T / 2.0) / (L - T / 2.0)
    if s < T:
        h = s - (1.0 - q) * s * s / (2.0 * T)
    else:
        h = q * s + (1.0 - q) * T / 2.0
    return k * 2.0 ** h


def assert_close(actual, expected, tolerance=EPSILON):
    if abs(actual - expected) > tolerance:
        raise AssertionError(f"Expected {expected}, received {actual}")


def validate_percent(percent):
    gain = gain_from_percent(percent)
    assert_close(classic_dr(0.0, gain), 0.0)
    middle_grey = 0.18
    protected_grey = middle_grey / gain
    assert_close(classic_dr(protected_grey, gain), middle_grey)
    for index in range(101):
        recovered = KNEE * index / 100
        assert_close(classic_dr(recovered / gain, gain), recovered)
    assert_close(classic_dr(WHITE, gain), WHITE)
    assert_close(shoulder(KNEE, gain), KNEE)
    h = 1e-6
    left_slope = (shoulder(KNEE, gain) - shoulder(KNEE - h, gain)) / h
    right_slope = (shoulder(KNEE + h, gain) - shoulder(KNEE, gain)) / h
    assert_close(left_slope, 1.0, 1e-5)
    assert_close(right_slope, 1.0, 1e-5)
    previous = -1.0
    for index in range(1001):
        output = classic_dr(index / 1000.0, gain)
        if not math.isfinite(output):
            raise AssertionError("Non-finite output")
        if output <= previous:
            raise AssertionError(f"Non-monotonic DR{percent}")
        previous = output
    if percent == 100:
        for value in [-0.1, 0.0, 0.01, 0.18, 0.5, 1.0, 2.0, 4.0]:
            assert_close(classic_dr(value, gain), value)
    assert_close(film_native(0.18 / gain, gain), 0.18)
    assert_close(film_native(1.0, gain), gain)


def validate_v2_gain(gain):
    if gain <= 1.0:
        for value in [-0.1, 0.0, 0.18, KNEE, WHITE, 4.0]:
            assert_close(classic_v2(value, gain), value)
        return
    L = math.log2(gain * WHITE / KNEE)
    B = math.log2(WHITE / KNEE)
    q = (B - V2_TRANSITION_STOPS / 2.0) / (L - V2_TRANSITION_STOPS / 2.0)
    if not (0.0 < q <= 1.0):
        raise AssertionError(f"Invalid V2 q={q} for gain={gain}")
    assert_close(classic_v2(KNEE, gain), KNEE)
    assert_close(classic_v2(gain * WHITE, gain), WHITE)
    transition = KNEE * 2.0 ** V2_TRANSITION_STOPS
    h = 1e-6
    left_slope = (classic_v2(transition, gain) - classic_v2(transition - h, gain)) / h
    right_slope = (classic_v2(transition + h, gain) - classic_v2(transition, gain)) / h
    if abs(left_slope - right_slope) > 1e-5:
        raise AssertionError(f"V2 transition derivative is discontinuous for gain={gain}")
    previous = -1.0
    for index in range(1001):
        value = gain * WHITE * index / 1000.0
        mapped = classic_v2(value, gain)
        if not math.isfinite(mapped) or mapped <= previous:
            raise AssertionError(f"V2 is non-finite or non-monotone for gain={gain}, index={index}")
        previous = mapped
    # The protected reference white is multiplied by g once, then mapped to w.
    assert_close(classic_v2(WHITE * gain, gain), WHITE)


def print_table():
    print("\nDR       Stops        Gain        Coefficient")
    print("-" * 50)
    for percent in PRESETS:
        gain = gain_from_percent(percent)
        print(f"DR{percent:<5}{stops_from_percent(percent):>8.4f} EV   {gain:>7.3f}x   "
              f"{shoulder_coefficient(gain):>12.6f}")


def plot_curves():
    try:
        import matplotlib.pyplot as plt
    except ImportError:
        print("Install matplotlib to generate curve graphs: pip install matplotlib")
        return
    figure, axes = plt.subplots(1, 2, figsize=(15, 6))
    for percent in [100, 150, 200, 300, 400, 600, 800]:
        gain = gain_from_percent(percent)
        scene = [gain * i / 2000.0 for i in range(2001)]
        axes[0].plot(scene, [shoulder(value, gain) for value in scene], label=f"DR{percent}")
        stops = [math.log2(max(value, 1e-8) / 0.18) for value in scene]
        axes[1].plot(stops, [shoulder(value, gain) for value in scene], label=f"DR{percent}")
    axes[0].set_title("Scene-linear DR curves")
    axes[0].set_xlabel("Recovered scene brightness")
    axes[0].set_ylabel("Mapped brightness")
    axes[0].set_xlim(0, 8)
    axes[0].set_ylim(0, 1.05)
    axes[1].set_title("Dynamic range by exposure stops")
    axes[1].set_xlabel("Stops relative to 18% grey")
    axes[1].set_ylabel("Mapped brightness")
    axes[1].set_xlim(-5, 6)
    axes[1].set_ylim(0, 1.05)
    for axis in axes:
        axis.grid(True, alpha=0.25)
        axis.legend()
    figure.tight_layout()
    figure.savefig("dynamic_range_curves.png", dpi=200)
    print("Saved dynamic_range_curves.png")


def main():
    print("Validating dynamic range mathematics...")
    for percent in range(100, 1601):
        validate_percent(percent)
        validate_v2_gain(gain_from_percent(percent))
    print("PASS: DR100 through DR1600 Classic V1 and Classic V2")
    print("PASS: Black point")
    print("PASS: Middle grey")
    print("PASS: White endpoint")
    print("PASS: Knee continuity")
    print("PASS: First derivative continuity")
    print("PASS: Monotonicity")
    print("PASS: DR100 identity")
    print_table()
    if "--plot" in sys.argv:
        plot_curves()


if __name__ == "__main__":
    main()
