from collections import defaultdict
from dataclasses import dataclass, field
from threading import Lock


def _escape_label(value: str) -> str:
    return value.replace("\\", "\\\\").replace("\n", "\\n").replace('"', '\\"')


@dataclass
class RequestMetrics:
    request_counts: dict[tuple[str, str, int], int] = field(
        default_factory=lambda: defaultdict(int)
    )
    duration_sums: dict[tuple[str, str, int], float] = field(
        default_factory=lambda: defaultdict(float)
    )
    error_counts: dict[tuple[str, int], int] = field(default_factory=lambda: defaultdict(int))
    _lock: Lock = field(default_factory=Lock)

    def record(self, method: str, path: str, status: int, duration_seconds: float) -> None:
        with self._lock:
            key = (method, path, status)
            self.request_counts[key] += 1
            self.duration_sums[key] += duration_seconds
            if status >= 400:
                self.error_counts[(method, status)] += 1

    def render(self) -> str:
        lines = [
            "# HELP ai_service_up AI Service process availability.",
            "# TYPE ai_service_up gauge",
            "ai_service_up 1",
            "# HELP ai_http_requests_total Total HTTP requests.",
            "# TYPE ai_http_requests_total counter",
        ]
        with self._lock:
            for (method, path, status), count in sorted(self.request_counts.items()):
                lines.append(
                    f'ai_http_requests_total{{method="{_escape_label(method)}",'
                    f'path="{_escape_label(path)}",status="{status}"}} {count}'
                )
            lines.extend(
                [
                    "# HELP ai_http_request_duration_seconds_sum Total request duration.",
                    "# TYPE ai_http_request_duration_seconds_sum counter",
                ]
            )
            for (method, path, status), duration in sorted(self.duration_sums.items()):
                lines.append(
                    f'ai_http_request_duration_seconds_sum{{method="{_escape_label(method)}",'
                    f'path="{_escape_label(path)}",status="{status}"}} {duration:.6f}'
                )
            lines.extend(
                [
                    "# HELP ai_http_errors_total Total HTTP error responses.",
                    "# TYPE ai_http_errors_total counter",
                ]
            )
            for (method, status), count in sorted(self.error_counts.items()):
                lines.append(
                    f'ai_http_errors_total{{method="{_escape_label(method)}",'
                    f'status="{status}"}} {count}'
                )
        return "\n".join(lines) + "\n"


request_metrics = RequestMetrics()
