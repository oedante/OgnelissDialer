package com.ogneliss.dialer.ui.vm

import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject

/**
 * ЧАСТИ DialerViewModel ОДНИМ НАБОРОМ (2.9.17–2.9.18, техдолг, этап 4).
 *
 * VM реализует интерфейсы частей делегированием (`ArchiveActions by parts.archive`),
 * а делегат должен быть известен уже в заголовке класса — то есть прийти
 * в конструктор. Набор — один параметр вместо пятнадцати: зависимости разделов
 * теперь у частей (аудит: «30 зависимостей» у VM).
 *
 * Всё @ViewModelScoped: у каждой VM свои части и один общий VmContext.
 */
// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class VmParts @Inject constructor(
    val ctx: VmContext,
    val callActions: CallActionsHolder,
    val swipe: SwipeSettingsPart,
    val archive: ArchivePart,
    val settings: SettingsPart,
    val pinned: PinnedPart,
    val notes: NotesPart,
    val reminders: RemindersPart,
    val blocking: BlockingPart,
    val contacts: ContactsPart,
    val tools: ToolsPart,
    // 2.9.18 (этап 4б)
    val journal: JournalPart,
    val search: SearchPart,
    val rows: RowsPart,
    val deletion: DeletionPart,
    val dialing: DialingPart,
    val ownNumber: OwnNumberPart
)
