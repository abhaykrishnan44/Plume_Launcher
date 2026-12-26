package dev.plume.home

import dev.plume.theme.Component
import dev.plume.theme.Insets
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.readPack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The empty room outside each child's box, checked against the bundled packs' real layout trees. */
class ChildRoomTest {
    private val themes: File = listOf(
        File("src/main/assets/themes"),
        File("app/src/main/assets/themes"),
    ).first { it.isDirectory }

    private fun layoutOf(id: String): Node = readPack(File(themes, "$id/theme.json").readBytes(), id).layout

    @Test fun classicScrollersGetTheirSideRoomFromTheRootPadding() {
        val root = layoutOf("classic")
        assertEquals(Insets(27, 48, 32, 48), root.padding)
        assertEquals(Insets(0, 48, 0, 48), childRoom(root, Insets.ZERO, 2))
        assertEquals(Insets(0, 48, 32, 48), childRoom(root, Insets.ZERO, 3))
    }

    @Test fun gapSeparatesMiddleSiblingsInARowOnBothSides() {
        val row = Node(
            type = NodeType.ROW,
            gap = 20,
            children = listOf(
                Node(component = Component.APPS),
                Node(component = Component.APPS),
                Node(component = Component.CARDS),
            ),
        )
        assertEquals(Insets(0, 20, 0, 20), childRoom(row, Insets.ZERO, 1))
    }
}
