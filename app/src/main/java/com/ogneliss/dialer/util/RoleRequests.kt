package com.ogneliss.dialer.util

import android.content.Intent

/**
 * ОКНО РОЛИ SMS С ОТВЕТОМ В ГЛАВНОМ ОКНЕ (2.10.0, техдолг: Activity Result API).
 *
 * Было: пункт настроек и кнопка в «Вопросах и ответах» сами звали
 * startActivityForResult с кодом SmsRole.REQUEST_CODE, а ответ разбирал
 * MainActivity.onActivityResult — оба метода устарели в androidx.activity. Стало:
 * MainActivity держит зарегистрированный приёмник (registerForActivityResult) и
 * открывает окно по этой просьбе; разбор отказа — там же (RoleAccess, RoleHelpDialog).
 *
 * Экраны со своим окном объяснения берут rememberSmsRoleRequest — этот путь для тех,
 * у кого его нет (настройки и «Вопросы и ответы» — не композиция).
 */
interface RoleRequests {
    /** Окно роли SMS по просьбе человека: отказ объясняется окном. Может бросить — оборачивать. */
    fun requestSmsRole(request: Intent)
}
