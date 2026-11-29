package com.ogneliss.dialer.ui.vm

import android.app.Application
import androidx.compose.runtime.Stable
import com.ogneliss.dialer.call.CallActions
import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.SimRepository
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject

/**
 * ДЕЙСТВИЯ ЗВОНКА — ОДИН ЭКЗЕМПЛЯР НА VM (2.9.18, техдолг, этап 4б).
 *
 * CallActions нужен и звонкам со свайпами (DialingPart), и поиску (сервисные
 * коды и IMEI в onQueryChange — SearchPart), и экранам (vm.actions). Раньше его
 * создавала сама VM; теперь — здесь, чтобы у всех был один и тот же, как было.
 * Поиск и звонки при этом не зависят друг от друга по кругу.
 */
// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class CallActionsHolder @Inject constructor(
    app: Application,
    simRepo: SimRepository,
    simRouter: SimRouter
) {
    val actions = CallActions(app, simRepo, simRouter::cachedSlot)
}
