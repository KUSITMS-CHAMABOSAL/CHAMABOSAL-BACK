#!/usr/bin/env python3
"""k6 CSV 결과를 1분 구간으로 나눠 VU 수, 초당 요청, p50/p95/p99, 에러율을 보여 준다.

k6 기본 요약은 실행 전체를 한 번에 집계해서 "몇 명부터 느려지는지"가 안 보인다.

    k6 run --out csv=loadtest/results/raw/stress.csv.gz ...
    python3 loadtest/scripts/stage_report.py loadtest/results/raw/stress.csv.gz [구간 초, 기본 60]
"""
import csv
import gzip
import sys
from collections import defaultdict


def percentile(values, p):
    if not values:
        return 0.0
    values = sorted(values)
    k = (len(values) - 1) * p / 100
    f = int(k)
    c = min(f + 1, len(values) - 1)
    return values[f] + (values[c] - values[f]) * (k - f)


def main(path, bucket_sec):
    opener = gzip.open if path.endswith('.gz') else open

    # 구간은 실행 시작 시각 기준으로 나눈다 (시계 기준으로 나누면 첫 구간이 잘림)
    with opener(path, 'rt') as f:
        stamps = [int(row['timestamp']) for row in csv.DictReader(f)]
    start, end = min(stamps), max(stamps)

    durations = defaultdict(list)
    failed = defaultdict(int)
    total = defaultdict(int)
    vus = defaultdict(int)

    with opener(path, 'rt') as f:
        for row in csv.DictReader(f):
            b = (int(row['timestamp']) - start) // bucket_sec
            name = row['metric_name']
            if name == 'http_req_duration':
                durations[b].append(float(row['metric_value']))
            elif name == 'http_req_failed':
                total[b] += 1
                failed[b] += int(float(row['metric_value']))
            elif name == 'vus':
                vus[b] = max(vus[b], int(float(row['metric_value'])))

    print(f"{'시작':>7} {'VU':>6} {'req/s':>8} {'p50':>8} {'p95':>8} {'p99':>8} {'에러율':>7}")
    for b in sorted(durations):
        d = durations[b]
        offset = b * bucket_sec
        # 마지막 구간은 bucket_sec보다 짧을 수 있어 실제 길이로 나눈다
        span = min(bucket_sec, end - start - offset + 1)
        partial = ' (짧은 구간)' if span < bucket_sec else ''
        err = failed[b] / total[b] * 100 if total[b] else 0
        print(f"{offset // 60:>3}분{offset % 60:02d}초 {vus[b]:>6} {len(d) / span:>8.1f} "
              f"{percentile(d, 50):>6.0f}ms {percentile(d, 95):>6.0f}ms {percentile(d, 99):>6.0f}ms {err:>6.2f}%{partial}")


if __name__ == '__main__':
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 60)
