package com.tksoft.goai

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

fun stoneReader() = StoneReader(File("src/main/assets/stone_cnn.weights").inputStream())

/** テスト用: 画像ファイルを読む */
fun readPixels(f: File): PixelImage {
    val src = ImageIO.read(f)
    return PixelImage(src.width, src.height, src.getRGB(0, 0, src.width, src.height, null, 0, src.width))
}

/**
 * 集めた画像 (tools/board_recognition/collect.py) から盤を探して書き出す道具。BOARD_FRAMES にフォルダを指定したときだけ動く。
 * BOARD_READ=1 なら石も読み、<フォルダ名>_read.tsv (ファイル名・上の段からの e/b/w の並び・自信のない点の数) も書く。
 * 出力はフォルダと同じ場所の <フォルダ名>_corners.tsv (ファイル名・路数・合い具合・四隅の x y)
 */
class BoardImageTools {
    @Test
    fun locateFrames() {
        val dir = System.getenv("BOARD_FRAMES")
        assumeTrue(dir != null)
        val folder = File(dir!!)
        val files = folder.listFiles { f -> f.extension in listOf("jpg", "png") }!!.sorted()
        val rows = files.parallelStream().map { f ->
            val t = System.nanoTime()
            val r = BoardLocator.find(readPixels(f), minScore = 0f)
            val ms = (System.nanoTime() - t) / 1_000_000
            if (r == null) "${f.name}\t0\t0\t$ms"
            else "${f.name}\t${r.size}\t${r.score}\t$ms\t" + r.corners.joinToString("\t") { "${it.x}\t${it.y}" }
        }.toList()
        if (System.getenv("BOARD_READ") != null) {
            val reader = stoneReader()
            File(folder.parentFile, folder.name + "_read.tsv").writeText(rows.parallelStream().map { row ->
                val p = row.split("\t")
                if (p[1] == "0") return@map "${p[0]}\t\t0"
                val c = p.drop(4).map { it.toFloat() }.chunked(2) { ImagePoint(it[0], it[1]) }
                val r = reader.read(readPixels(File(folder, p[0])), c, p[1].toInt())!!
                val s = (0 until r.board.size).joinToString("") { y -> (0 until r.board.size).joinToString("") { x -> "ebw"[r.board[x, y].ordinal].toString() } }
                "${p[0]}\t$s\t${r.unsure.size}"
            }.toList().joinToString("\n") + "\n")
        }
        File(folder.parentFile, folder.name + "_corners.tsv").writeText(rows.joinToString("\n") + "\n")
    }
}
