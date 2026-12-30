package io.github.sudiptasn.streamshelf.ui.streams

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sudiptasn.streamshelf.torrents.TorrentAnswer
import io.github.sudiptasn.streamshelf.torrents.TorrentQuestion
import io.github.sudiptasn.streamshelf.torrents.Torrents
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.formatBytes
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.theme.Palette

/** The questions of `TorrentGate`, over whatever screen is shown (also over the streams sheet). */
@Composable
fun TorrentQuestions() {
    val question by Torrents.gate.question.collectAsStateWithLifecycle()
    question?.let { TorrentQuestionDialog(it) }
}

@Composable
private fun TorrentQuestionDialog(question: TorrentQuestion) {
    val size = question.sizeBytes?.takeIf { it > 0 }?.let { " (${formatBytes(it)})" }.orEmpty()
    AlertDialog(
        onDismissRequest = { question.answer(TorrentAnswer.NO) },
        title = { Text("Watch on mobile data?") },
        text = { Text("It can use more data than the size of the video$size.") },
        confirmButton = { TextButton(onClick = { question.answer(TorrentAnswer.YES) }) { Text("Watch") } },
        dismissButton = { TextButton(onClick = { question.answer(TorrentAnswer.NO) }) { Text("Cancel", color = shade(Palette.TextDim)) } },
        containerColor = Palette.Slate,
    )
}
