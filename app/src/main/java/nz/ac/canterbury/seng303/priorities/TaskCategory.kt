package nz.ac.canterbury.seng303.priorities

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class TaskCategory(
    val displayName: String,
    val icon: ImageVector,
    val color: Color
) {
    UNIVERSITY("University", Icons.Default.School, Color(0xFF6366F1)),
    PERSONAL_PROJECT("Personal Projects", Icons.Default.Build, Color(0xFF8B5CF6)),
    CHORES("Chores", Icons.Default.Home, Color(0xFF10B981)),
    WORK("Work", Icons.Default.Work, Color(0xFFF59E0B)),
    HEALTH("Health & Fitness", Icons.Default.Person, Color(0xFFEC4899)),
    OTHER("Other", Icons.Default.MoreHoriz, Color(0xFF6B7280))
}