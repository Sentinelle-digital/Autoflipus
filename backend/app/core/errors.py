class ScraperError(Exception):
    """Base error for the scraping backend."""


class RobotsDisallowed(ScraperError):
    def __init__(self, url: str, user_agent: str = ""):
        self.url = url
        self.user_agent = user_agent
        detail = f"robots.txt disallows {url}"
        if user_agent:
            detail += f" for {user_agent}"
        super().__init__(detail)


class SourcePaused(ScraperError):
    def __init__(self, source: str, retry_after_seconds: float):
        self.source = source
        self.retry_after_seconds = max(0.0, retry_after_seconds)
        super().__init__(
            f"source '{source}' is in soft-mode pause for {int(self.retry_after_seconds)}s"
        )


class FetchBlocked(ScraperError):
    def __init__(self, source: str, url: str, status: int, reason: str):
        self.source = source
        self.url = url
        self.status = status
        self.reason = reason
        super().__init__(f"blocked on {source} ({status or 'network'}): {reason}")


class FetchFailed(ScraperError):
    def __init__(self, source: str, url: str, reason: str):
        self.source = source
        self.url = url
        self.reason = reason
        super().__init__(f"fetch failed on {source}: {reason}")
