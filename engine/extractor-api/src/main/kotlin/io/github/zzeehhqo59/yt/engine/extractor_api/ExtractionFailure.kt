package io.github.zzeehhqo59.yt.engine.extractor_api

enum class FailureKind { NETWORK, RATE_LIMITED, PROVIDER, EXPIRED_PAGE }

class ExtractionFailure(val kind: FailureKind, cause: Throwable? = null) :
    Exception(kind.name, cause)
