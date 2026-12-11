package com.orbin.presentation.immersive

internal fun ImmersiveSession.openThread(): ImmersiveStep {
    val post = current() ?: return alone()
    return copy(menuOpen = false).with(ImmersiveEffect.OpenThread(post))
}

internal fun ImmersiveSession.mark(
    saved: Boolean?,
    watched: Boolean?,
): ImmersiveStep {
    val post = current() ?: return alone()
    val updated =
        post.copy(
            saved = saved ?: post.saved,
            watched = watched ?: post.watched,
        )
    val effect =
        if (saved != null) {
            ImmersiveEffect.Save(updated, saved)
        } else {
            ImmersiveEffect.Watch(updated, watched == true)
        }
    val revised = posts.map { if (it.id == post.id) updated else it }
    return copy(posts = revised, menuOpen = false).with(effect)
}

internal fun ImmersiveSession.share(): ImmersiveStep {
    val post = current() ?: return alone()
    val url = currentFile()?.sourceUrl?.takeIf { it.isNotBlank() }
    val text = post.title.ifBlank { post.board }
    return copy(menuOpen = false).with(ImmersiveEffect.Share(text, url))
}

internal fun ImmersiveSession.hideCurrent(): ImmersiveStep {
    val post = current() ?: return alone()
    val next = posts.filterNot { it.id == post.id }
    val nextIndex = index.coerceAtMost(next.lastIndex.coerceAtLeast(0))
    return copy(
        posts = next,
        index = nextIndex,
        fileIndex = 0,
        scale = IMMERSIVE_MIN_SCALE,
        fast = false,
        menuOpen = false,
    ).with(ImmersiveEffect.Hide(post))
}

internal fun ImmersiveSession.saveFile(): ImmersiveStep {
    val post = current() ?: return alone()
    val file = currentFile() ?: return alone()
    return copy(menuOpen = false).with(ImmersiveEffect.SaveFile(post, file))
}
