package youthoob.android.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** Asks for a few megabytes at a time. YouTube slows down anyone who asks for a whole file at once. */
@UnstableApi
class PiecesDataSource(private val source: DataSource) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L
    private var end = 0L
    private var pieceEnd = 0L
    private var open = false

    override fun open(dataSpec: DataSpec): Long {
        val size = SIZE.find(dataSpec.uri.toString())?.groupValues?.get(1)?.toLongOrNull()
        // Not one of YouTube's files, such as a livestream's list.
        if (size == null) {
            spec = null
            open = true
            return source.open(dataSpec)
        }
        spec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) size else minOf(size, position + dataSpec.length)
        if (position < end) openPiece() else pieceEnd = position
        return end - position
    }

    private fun openPiece() {
        val length = minOf(PIECE, end - position)
        source.open(spec!!.buildUpon().setPosition(position).setLength(length).build())
        open = true
        pieceEnd = position + length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (spec == null) return source.read(buffer, offset, length)
        if (position >= end) return C.RESULT_END_OF_INPUT
        if (position >= pieceEnd) {
            closePiece()
            openPiece()
        }
        val count = source.read(buffer, offset, length)
        if (count > 0) position += count
        return count
    }

    private fun closePiece() {
        if (open) source.close()
        open = false
    }

    override fun getUri(): Uri? = source.uri
    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders
    override fun addTransferListener(transferListener: TransferListener) = source.addTransferListener(transferListener)
    override fun close() = closePiece()

    class Factory(private val factory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource() = PiecesDataSource(factory.createDataSource())
    }

    private companion object {
        const val PIECE = 2L * 1024 * 1024
        val SIZE = Regex("[?&]clen=(\\d+)")
    }
}
