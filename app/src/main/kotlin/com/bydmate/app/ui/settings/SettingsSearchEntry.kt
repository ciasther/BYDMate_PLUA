package com.bydmate.app.ui.settings

import androidx.annotation.StringRes
import com.bydmate.app.R

internal data class SettingsSearchEntry(
    @StringRes val titleRes: Int,
    val section: SettingsSection,
    val page: AssistantPage? = null,
)

private fun rows(section: SettingsSection, page: AssistantPage?, vararg titles: Int) =
    titles.map { SettingsSearchEntry(it, section, page) }

private fun assistant(page: AssistantPage, vararg titles: Int) =
    rows(SettingsSection.VOICE, page, *titles)

internal val SETTINGS_SEARCH_INDEX: List<SettingsSearchEntry> =
    assistant(
        AssistantPage.MAIN,
        R.string.settings_assistant_persona_header,
        R.string.settings_agent_name_label,
        R.string.settings_agent_persona_label,
        R.string.settings_agent_memory_title,
        R.string.settings_tts_toggle,
        R.string.settings_voice_close_after_command_label,
        R.string.voice_help_entry_title,
        R.string.settings_route_navigator_label,
        R.string.settings_music_app_label,
    ) + assistant(
        AssistantPage.LANGUAGE,
        R.string.settings_assistant_lang_page_title,
        R.string.setup_step_language,
    ) + assistant(
        AssistantPage.CONNECTION,
        R.string.setup_step_connection,
        R.string.setup_mode_smart_title,
        R.string.setup_key_q_openrouter,
        R.string.setup_key_q_google,
        R.string.setup_conn_google_title,
        R.string.settings_conn_name_label,
        R.string.settings_conn_base_url_label,
        R.string.settings_conn_api_key_label,
        R.string.settings_conn_model_label,
        R.string.settings_custom_extra_json_label,
        R.string.settings_conn_model_section,
        R.string.settings_search_status_title,
        R.string.settings_model_primary,
        R.string.settings_model_fallback,
        R.string.settings_openrouter_model_title,
        R.string.agent_exa_api_key_label,
    ) + assistant(
        AssistantPage.VOICE,
        R.string.setup_step_voice,
        R.string.settings_tts_rate_label,
        R.string.settings_tts_liveliness_label,
        R.string.settings_tts_preview_button,
        R.string.settings_minimax_provider_label,
    ) + assistant(
        AssistantPage.BUTTON,
        R.string.setup_step_button,
        R.string.setup_btn_q,
    ) + assistant(
        AssistantPage.MORE,
        R.string.settings_assistant_more_title,
        R.string.settings_asr_gigaam_title,
        R.string.settings_voice_journal_entry_title,
        R.string.settings_agent_debug_row_title,
        R.string.settings_voice_native_assistant_header,
        R.string.settings_voice_disable_native_label,
    ) + rows(
        SettingsSection.WIDGET,
        null,
        R.string.settings_widget_show_soc_label,
        R.string.settings_widget_hide_youtube_label,
        R.string.settings_widget_home_only_label,
        R.string.settings_widget_hide_apps_label,
        R.string.settings_widget_opacity_label,
        R.string.settings_widget_scale_label,
        R.string.settings_widget_reset_position_button,
        R.string.settings_widget_left_tap_zoning_label,
        R.string.settings_widget_left_tap_mode_label,
        R.string.settings_widget_buttons_label,
        R.string.settings_widget_left_tap_label,
        R.string.plua_projection_compat_label,
        R.string.plua_projection_yield_key_label,
        R.string.plua_projection_apps_label,
    ) + rows(
        SettingsSection.DISPLAY,
        null,
        R.string.settings_display_card_mirror_title,
        R.string.settings_cluster_auto_container_title,
        R.string.settings_projection_mode_title,
        R.string.settings_cluster_full_display_title,
        R.string.settings_display_button_title,
        R.string.settings_display_app_title,
        R.string.settings_display_size_width,
        R.string.settings_display_size_height,
        R.string.settings_display_offset_x,
        R.string.settings_display_offset_y,
        R.string.settings_display_scale,
        R.string.settings_display_card_hud_title,
        R.string.settings_hud_speed_sign_title,
        R.string.settings_hud_mode_title,
        R.string.settings_hud_check_title,
        R.string.settings_cluster_music_card_title,
        R.string.settings_blindspot_header,
        R.string.settings_blindspot_threshold_title,
        R.string.settings_blindspot_max_show_title,
        R.string.settings_blindspot_pip_width_title,
        R.string.settings_blindspot_rotate_title,
        R.string.settings_blindspot_position_title,
        R.string.settings_blindspot_both_main_title,
        R.string.settings_blindspot_left_position_title,
        R.string.settings_blindspot_both_cluster_title,
        R.string.settings_blindspot_glow_title,
    ) + rows(
        SettingsSection.SPLIT,
        null,
        R.string.settings_split_enable_title,
        R.string.settings_split_mechanism_title,
        R.string.settings_split_wide_app_title,
        R.string.settings_split_narrow_app_title,
        R.string.settings_split_clear_pair_title,
        R.string.settings_split_key_title,
        R.string.settings_split_tap_title,
    ) + rows(
        SettingsSection.BATTERY,
        null,
        R.string.settings_battery_capacity_label,
        R.string.settings_charge_connector_label,
        R.string.settings_tariff_periods_title,
        R.string.settings_consumption_good_label,
        R.string.settings_consumption_bad_label,
        R.string.settings_range_calc_method_label,
        R.string.settings_range_calc_edit_table_button,
    ) + rows(
        SettingsSection.INTEGRATIONS,
        null,
        R.string.settings_abrp_telemetry_label,
        R.string.settings_abrp_token_label,
        R.string.settings_abrp_location_label,
        R.string.settings_webhook_label,
        R.string.settings_webhook_url_label,
        R.string.settings_webhook_secret_label,
        R.string.settings_webhook_location_label,
    ) + rows(
        SettingsSection.SERVICE,
        null,
        R.string.settings_knob_play_pause_title,
        R.string.settings_adb_restore_title,
        R.string.settings_cloud_wifi_title,
        R.string.settings_off_wifi_title,
        R.string.settings_off_usb_title,
        R.string.plua_region_title,
        R.string.settings_car_language_title,
        R.string.settings_timezone_lock_title,
        R.string.settings_quiet_notification_title,
        R.string.settings_config_save_title,
        R.string.settings_config_restore_button,
        R.string.settings_preset_save_title,
        R.string.settings_preset_apply_title,
        R.string.settings_reset_seat_channel,
        R.string.settings_reset_trip_source,
        R.string.settings_log_recording_start_button,
        R.string.settings_fid_recorder_title,
        R.string.settings_fid_dump_button,
        R.string.settings_tg_log_auto_title,
        R.string.settings_tg_report_off_title,
        R.string.settings_tg_backup_token_label,
    ) + rows(
        SettingsSection.APP,
        null,
        R.string.settings_language_title,
        R.string.settings_font_scale_title,
        R.string.settings_app_units_header,
        R.string.settings_app_distance_label,
        R.string.settings_app_pressure_unit_label,
        R.string.settings_app_currency_label,
        R.string.settings_map_tile_source_label,
        R.string.settings_update_dialog_title,
        R.string.settings_update_check_toggle_label,
        R.string.settings_update_check_button,
        R.string.settings_donate_header,
        R.string.settings_about_header,
    )

/** Cloud-assistant rows the assistant pages do not show for the local-only languages. */
private val CLOUD_ONLY_TITLES = setOf(
    R.string.settings_assistant_persona_header,
    R.string.settings_agent_persona_label,
    R.string.settings_agent_memory_title,
    R.string.settings_minimax_provider_label,
    R.string.settings_agent_debug_row_title,
)

/** The index without the rows hidden for the current assistant language. */
internal fun visibleSearchIndex(localOnly: Boolean): List<SettingsSearchEntry> = SETTINGS_SEARCH_INDEX.filter {
    if (localOnly) {
        it.page != AssistantPage.CONNECTION && it.titleRes !in CLOUD_ONLY_TITLES
    } else {
        it.titleRes != R.string.voice_help_entry_title
    }
}
