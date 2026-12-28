# Dalil performance log

Every turn writes one timing line. It is the only source of the numbers in this file, so a figure
here can always be traced back to a log line and re-measured.

```
turn 3: look 412 ms, first text 188 ms, first act 640 ms, total 2610 ms | look=412 first_text=600 first_act=640 done=2610
```

The part after `|` is `Timing.summary()`: milliseconds from the start of the turn, in the order the
marks happened. `Timing.kt` owns the vocabulary so the same name always means the same moment.

| Mark | Written when | What it measures |
| --- | --- | --- |
| `look` | the observation is ready | screen read plus screenshot |
| `first_text` | the first token of the reply arrives | provider latency to first token |
| `first_act` | the first command starts running | decision plus dispatch start |
| `done` | the turn ends | everything, including waits for the phone |

## How to collect a sample

1. Install the build being measured and turn on the in-app log (`L`), or read the same lines with `adb logcat -s Dalil`.
2. Use one phone, one provider, one model, and the same starting screen for every trial.
3. Run the same request at least ten times. Record every trial, including the ones that fail.
4. Report the median and the slowest trial. With ten trials the slowest is the p90; do not call it a p95.

## Results

Nothing recorded yet. The table below is the shape a sample takes, filled in after a real run.

| Date | Build | Phone | Provider and model | Task | Trials | `look` median / max | `first_text` median / max | `done` median / max |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
|  |  |  |  |  |  |  |  |  |

Rules that keep the table honest:

- A turn that never produced a token is recorded as a failure, not dropped.
- A screenshot dropped for age (`screenshot dropped: … ms old`) is a slow observation, not a fast one.
- Device and network are named. A number without them cannot be compared with anything.
