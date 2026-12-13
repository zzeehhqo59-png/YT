package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.CommentPage

interface CommentsProvider {
    /** Parent ID scopes a reply continuation; all tokens expire in the current process. */
    suspend fun comments(videoId: String, continuation: String? = null, parentId: String? = null): CommentPage
}
