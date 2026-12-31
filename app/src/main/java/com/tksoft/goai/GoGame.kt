package com.tksoft.goai

/** 石の色。EMPTY は空点 */
enum class Stone {
    EMPTY, BLACK, WHITE;

    val opponent: Stone
        get() = when (this) {
            BLACK -> WHITE
            WHITE -> BLACK
            EMPTY -> EMPTY
        }

    /** GTP の色指定 ("B" / "W") */
    val gtp: String get() = if (this == BLACK) "B" else "W"
}

/** 着手。pass は盤上の位置を持たない */
sealed class Move {
    data class Play(val x: Int, val y: Int) : Move()
    data object Pass : Move()
}

data class MoveRecord(val color: Stone, val move: Move)

/**
 * 盤面 (不変)。座標は x = 左から 0.., y = 上から 0..
 * 将棋と違って駒の動きは無く、着手は「空点に石を置き、呼吸点の無くなった相手の石を取る」だけ
 */
class Board private constructor(val size: Int, private val cells: Array<Stone>) {
    constructor(size: Int) : this(size, Array(size * size) { Stone.EMPTY })

    operator fun get(x: Int, y: Int): Stone = cells[y * size + x]

    fun isOnBoard(x: Int, y: Int) = x in 0 until size && y in 0 until size

    private fun neighbors(x: Int, y: Int): List<Pair<Int, Int>> =
        listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).filter { (nx, ny) -> isOnBoard(nx, ny) }

    /** (x, y) の石を含む連と、その呼吸点の数 */
    private fun groupAndLiberties(x: Int, y: Int, cells: Array<Stone>): Pair<Set<Int>, Int> {
        val color = cells[y * size + x]
        val group = mutableSetOf(y * size + x)
        val liberties = mutableSetOf<Int>()
        val stack = ArrayDeque(listOf(x to y))
        while (stack.isNotEmpty()) {
            val (cx, cy) = stack.removeLast()
            for ((nx, ny) in neighbors(cx, cy)) {
                val i = ny * size + nx
                when (cells[i]) {
                    Stone.EMPTY -> liberties.add(i)
                    color -> if (group.add(i)) stack.addLast(nx to ny)
                    else -> {}
                }
            }
        }
        return group to liberties.size
    }

    /**
     * (x, y) に color の石を置いた結果。置けない (石がある・自殺手) 場合は null。
     * コウの判定は局面の履歴が要るので GoGame で行う
     */
    fun play(x: Int, y: Int, color: Stone): PlayResult? {
        if (!isOnBoard(x, y) || this[x, y] != Stone.EMPTY) return null
        val next = cells.copyOf()
        next[y * size + x] = color
        var captured = 0
        for ((nx, ny) in neighbors(x, y)) {
            if (next[ny * size + nx] != color.opponent) continue
            val (group, libs) = groupAndLiberties(nx, ny, next)
            if (libs == 0) {
                group.forEach { next[it] = Stone.EMPTY }
                captured += group.size
            }
        }
        // 自殺手は禁止 (日本ルール・中国ルールとも)
        if (groupAndLiberties(x, y, next).second == 0) return null
        return PlayResult(Board(size, next), captured)
    }

    fun withoutStones(points: Collection<Pair<Int, Int>>): Board {
        val next = cells.copyOf()
        points.forEach { (x, y) -> next[y * size + x] = Stone.EMPTY }
        return Board(size, next)
    }

    /** 石を取らずに (x, y) に石を置いた盤 (読み筋を一枚の図にするとき、取られた石を残すため) */
    fun withStone(x: Int, y: Int, color: Stone): Board {
        val next = cells.copyOf()
        next[y * size + x] = color
        return Board(size, next)
    }

    /** 呼吸点の無い石 (写真の読み違いなどで、ありえない局面になっているとき)。無ければ空 */
    fun stonesWithoutLiberties(): Set<Pair<Int, Int>> {
        val seen = mutableSetOf<Int>()
        val out = mutableSetOf<Pair<Int, Int>>()
        for (i in cells.indices) {
            if (cells[i] == Stone.EMPTY || i in seen) continue
            val (group, libs) = groupAndLiberties(i % size, i / size, cells)
            seen.addAll(group)
            if (libs == 0) group.forEach { out.add(it % size to it / size) }
        }
        return out
    }

    /** color の石のある点 (上の段から、左から) */
    fun points(color: Stone): List<Pair<Int, Int>> =
        cells.indices.filter { cells[it] == color }.map { it % size to it / size }

    fun count(color: Stone) =cells.count { it == color }

    override fun equals(other: Any?) = other is Board && other.size == size && other.cells.contentEquals(cells)
    override fun hashCode() = cells.contentHashCode()

    data class PlayResult(val board: Board, val captured: Int)
}

/** 盤上の点と GTP の座標 ("D5" など。I は使わず、行番号は下から数える) の変換 */
object GtpCoord {
    private const val LETTERS = "ABCDEFGHJKLMNOPQRSTUV"

    fun toGtp(move: Move, size: Int): String = when (move) {
        is Move.Pass -> "pass"
        is Move.Play -> "${LETTERS[move.x]}${size - move.y}"
    }

    /** 画面に出す座標。盤の座標と同じく左上を 1A にする (列は左から数字、行は上から記号) */
    fun display(move: Move, passLabel: String): String = when (move) {
        is Move.Pass -> passLabel
        is Move.Play -> "${move.x + 1}${LETTERS[move.y]}"
    }

    /** "pass" / "resign" 以外の不正な文字列は null */
    fun fromGtp(s: String, size: Int): Move? {
        val t = s.trim().uppercase()
        if (t == "PASS") return Move.Pass
        if (t.length < 2) return null
        val x = LETTERS.indexOf(t[0])
        val row = t.substring(1).toIntOrNull() ?: return null
        val y = size - row
        if (x !in 0 until size || y !in 0 until size) return null
        return Move.Play(x, y)
    }
}

/**
 * 対局の状態 (不変)。手の履歴から盤面を作り直せるようにしておき、待ったは履歴を切り詰めるだけにする
 */
class GoGame private constructor(
    val size: Int,
    /** 最初から置いてある黒石 (置石。写真から読み込んだ局面などでは盤にあった黒石) */
    val handicapStones: List<Pair<Int, Int>>,
    /** 最初から置いてある白石 (写真から読み込んだ局面や、SGF の AW) */
    val whiteStones: List<Pair<Int, Int>>,
    /** 初期局面の手番 */
    val firstToPlay: Stone,
    /**
     * 初期局面までに取られた石の差 (取られた白石 - 取られた黒石)。黒が多く取っていれば正。
     * 写真から読み込んだ局面ではアゲハマの数が分からないが、日本ルールの目数には差だけが効く
     */
    val startCaptures: Int,
    /** 初期局面までに黒白が同じだけ取っていた分。黒のアゲハマは これ + 差が正の分、白は これ + 差が負の分 */
    val startCapturesEach: Int,
    val moves: List<MoveRecord>,
    /** moves の各手の後の盤面。positions[0] は初期局面 */
    private val positions: List<Board>,
    /** 取った石の数 (アゲハマ)。黒が取った白石, 白が取った黒石 */
    val capturedByBlack: Int,
    val capturedByWhite: Int,
) {
    /** firstToPlay を省くと、置き碁は白から、それ以外は黒から */
    constructor(
        size: Int,
        handicapStones: List<Pair<Int, Int>> = emptyList(),
        whiteStones: List<Pair<Int, Int>> = emptyList(),
        firstToPlay: Stone = defaultFirst(handicapStones, whiteStones),
        startCaptures: Int = 0,
        startCapturesEach: Int = 0,
    ) : this(
        size, handicapStones, whiteStones, firstToPlay, startCaptures, startCapturesEach, emptyList(),
        listOf(
            whiteStones.fold(handicapStones.fold(Board(size)) { b, (x, y) -> b.withStone(x, y, Stone.BLACK) }) { b, (x, y) ->
                b.withStone(x, y, Stone.WHITE)
            }
        ),
        startCapturesEach + startCaptures.coerceAtLeast(0), startCapturesEach + (-startCaptures).coerceAtLeast(0),
    )

    /** 普通の対局の始まり (何も無い盤か置き碁) ではなく、途中の局面から始まるか */
    val isSetup: Boolean
        get() = whiteStones.isNotEmpty() || startCaptures != 0 || startCapturesEach != 0 || handicapStones.size > 9 || firstToPlay != defaultFirst(handicapStones, whiteStones)

    /** 設定の「置石」に当たる数。途中の局面から始まるときは 0 */
    val handicapCount: Int get() = if (isSetup) 0 else handicapStones.size

    /** 同じ初期局面から始まるか */
    fun sameStart(other: GoGame): Boolean =
        size == other.size && handicapStones == other.handicapStones && whiteStones == other.whiteStones &&
            firstToPlay == other.firstToPlay && startCaptures == other.startCaptures && startCapturesEach == other.startCapturesEach

    val board: Board get() = positions.last()

    /** moveCount 手を打った後の盤面 (0 は初期局面) */
    fun boardAt(moveCount: Int): Board = positions[moveCount.coerceIn(0, moves.size)]

    val toPlay: Stone get() = if (moves.size % 2 == 0) firstToPlay else firstToPlay.opponent

    val lastMove: MoveRecord? get() = moves.lastOrNull()

    /** 直前の2手が連続パスなら終局 */
    val isEndedByPasses: Boolean
        get() = moves.size >= 2 && moves.takeLast(2).all { it.move is Move.Pass }

    /**
     * 着手の結果。打てない場合は null。
     * コウは「直前の局面に戻る手」を禁止する (単純コウ)。三コウなどの同形反復はエンジン側の判定に任せる
     */
    fun play(move: Move): GoGame? {
        val color = toPlay
        return when (move) {
            is Move.Pass -> GoGame(
                size, handicapStones, whiteStones, firstToPlay, startCaptures, startCapturesEach, moves + MoveRecord(color, move), positions + board,
                capturedByBlack, capturedByWhite,
            )
            is Move.Play -> {
                val result = board.play(move.x, move.y, color) ?: return null
                if (positions.size >= 2 && result.board == positions[positions.size - 2]) return null
                GoGame(
                    size, handicapStones, whiteStones, firstToPlay, startCaptures, startCapturesEach, moves + MoveRecord(color, move), positions + result.board,
                    capturedByBlack + if (color == Stone.BLACK) result.captured else 0,
                    capturedByWhite + if (color == Stone.WHITE) result.captured else 0,
                )
            }
        }
    }

    fun isLegal(move: Move) = play(move) != null

    /** 最後の n 手を取り消す */
    fun undo(n: Int = 1): GoGame {
        var g = GoGame(size, handicapStones, whiteStones, firstToPlay, startCaptures, startCapturesEach)
        moves.dropLast(n.coerceAtMost(moves.size)).forEach { g = g.play(it.move)!! }
        return g
    }

    companion object {
        private fun defaultFirst(black: List<Pair<Int, Int>>, white: List<Pair<Int, Int>>) =
            if (black.isNotEmpty() && white.isEmpty()) Stone.WHITE else Stone.BLACK

        /**
         * 盤上の石の数と手番から、それまでに取られた石の差 (取られた白石 - 取られた黒石) を求める。
         * 交互に打っていれば、黒番なら打った数は同じ、白番なら黒が 1 手多い。
         * 置き碁 (handicap 子) では白から打つので、白番なら打った数は同じ、黒番なら白が 1 手多い。
         * パスのあった碁・部分図の詰碁では合わない
         */
        fun estimateCaptures(board: Board, toPlay: Stone, handicap: Int = 0): Int =
            board.count(Stone.BLACK) - board.count(Stone.WHITE) - (if (toPlay == Stone.WHITE) 1 else 0) -
                (if (handicap >= 2) handicap - 1 else 0)

        /**
         * 盤上の石から置石の数を推し量る。置石の位置がすべて黒で、その数だけ黒が多いと見ると
         * アゲハマの差が一番小さくなるもの。互先と見ても同じくらい合うなら 0、置石の数どうしなら多いほう
         */
        fun guessHandicap(board: Board): Int {
            val more = board.count(Stone.BLACK) - board.count(Stone.WHITE)
            // 黒が多い数は、互先なら 0 か 1、h 子なら h - 1 か h になる。そこからの外れ
            fun off(h: Int) = maxOf(0, more - maxOf(1, h), maxOf(0, h - 1) - more)
            return (listOf(0) + (9 downTo 2).filter { h ->
                val points = handicapPoints(board.size, h)
                points.size == h && points.toSet().size == h && points.all { (x, y) -> x in 0 until board.size && y in 0 until board.size && board[x, y] == Stone.BLACK }
            }).minBy { off(it) }
        }

        /** 読み取った局面の手番の見当。交互に打っていれば、石の数で決まる */
        fun guessToPlay(board: Board, handicap: Int): Stone =
            if (board.count(Stone.BLACK) - board.count(Stone.WHITE) >= maxOf(1, handicap)) Stone.WHITE else Stone.BLACK

        /** 9路盤の置石の位置 (日本の慣例: 星 → 天元) */
        fun handicapPoints(size: Int, count: Int): List<Pair<Int, Int>> {
            if (count < 2) return emptyList()
            val e = if (size >= 13) 3 else 2
            val far = size - 1 - e
            val mid = size / 2
            val corners = listOf(far to e, e to far, far to far, e to e)
            val sides = listOf(e to mid, far to mid, mid to e, mid to far)
            val center = mid to mid
            return when (count) {
                2, 3, 4 -> corners.take(count)
                5 -> corners + center
                6 -> corners + sides.take(2)
                7 -> corners + sides.take(2) + center
                8 -> corners + sides
                else -> corners + sides + center
            }
        }
    }
}
