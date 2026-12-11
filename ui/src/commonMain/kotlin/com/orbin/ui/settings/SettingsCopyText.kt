package com.orbin.ui.settings

import com.orbin.presentation.settings.SettingsCopy
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.settings_about
import com.orbin.ui.resources.settings_add_again
import com.orbin.ui.resources.settings_add_site
import com.orbin.ui.resources.settings_amoled
import com.orbin.ui.resources.settings_amoled_summary
import com.orbin.ui.resources.settings_animate_collapse
import com.orbin.ui.resources.settings_animate_hide
import com.orbin.ui.resources.settings_animate_transitions
import com.orbin.ui.resources.settings_app_lock
import com.orbin.ui.resources.settings_appearance
import com.orbin.ui.resources.settings_ask_photos
import com.orbin.ui.resources.settings_auto_scroll
import com.orbin.ui.resources.settings_autoplay
import com.orbin.ui.resources.settings_back_opens_drawer
import com.orbin.ui.resources.settings_backup
import com.orbin.ui.resources.settings_backup_exported
import com.orbin.ui.resources.settings_backup_failed
import com.orbin.ui.resources.settings_backup_imported
import com.orbin.ui.resources.settings_backup_invalid
import com.orbin.ui.resources.settings_body_font
import com.orbin.ui.resources.settings_bottom_labels
import com.orbin.ui.resources.settings_cancel
import com.orbin.ui.resources.settings_card_autoplay
import com.orbin.ui.resources.settings_catalog
import com.orbin.ui.resources.settings_catalog_sort
import com.orbin.ui.resources.settings_check_updates
import com.orbin.ui.resources.settings_clear_activity
import com.orbin.ui.resources.settings_clear_downloads
import com.orbin.ui.resources.settings_clear_failed
import com.orbin.ui.resources.settings_clear_images
import com.orbin.ui.resources.settings_clear_incomplete
import com.orbin.ui.resources.settings_clear_media
import com.orbin.ui.resources.settings_clear_name_device
import com.orbin.ui.resources.settings_clear_name_history
import com.orbin.ui.resources.settings_clear_name_images
import com.orbin.ui.resources.settings_clear_name_memory
import com.orbin.ui.resources.settings_clear_name_search
import com.orbin.ui.resources.settings_clear_name_videos
import com.orbin.ui.resources.settings_clear_name_web
import com.orbin.ui.resources.settings_clear_video
import com.orbin.ui.resources.settings_cleared
import com.orbin.ui.resources.settings_cloud_delete
import com.orbin.ui.resources.settings_cloud_enable
import com.orbin.ui.resources.settings_cloud_now
import com.orbin.ui.resources.settings_colorful_indents
import com.orbin.ui.resources.settings_columns_landscape
import com.orbin.ui.resources.settings_columns_portrait
import com.orbin.ui.resources.settings_comment_theme
import com.orbin.ui.resources.settings_compact_rows
import com.orbin.ui.resources.settings_confirm_again
import com.orbin.ui.resources.settings_confirm_exit
import com.orbin.ui.resources.settings_current_site
import com.orbin.ui.resources.settings_data
import com.orbin.ui.resources.settings_data_saving
import com.orbin.ui.resources.settings_deep_scan
import com.orbin.ui.resources.settings_deleted_archive
import com.orbin.ui.resources.settings_dim_screen
import com.orbin.ui.resources.settings_dim_viewed
import com.orbin.ui.resources.settings_dns_fallback
import com.orbin.ui.resources.settings_dns_hint
import com.orbin.ui.resources.settings_dns_provider
import com.orbin.ui.resources.settings_dns_strict
import com.orbin.ui.resources.settings_download_organization
import com.orbin.ui.resources.settings_engine_fourchan
import com.orbin.ui.resources.settings_engine_lynxchan
import com.orbin.ui.resources.settings_engine_other
import com.orbin.ui.resources.settings_engine_tinyib
import com.orbin.ui.resources.settings_engine_vichan
import com.orbin.ui.resources.settings_engine_wakaba
import com.orbin.ui.resources.settings_expanded_links
import com.orbin.ui.resources.settings_expanded_toolbar
import com.orbin.ui.resources.settings_export
import com.orbin.ui.resources.settings_fab_action
import com.orbin.ui.resources.settings_feed_layout
import com.orbin.ui.resources.settings_feed_scrollbar
import com.orbin.ui.resources.settings_filter_rules
import com.orbin.ui.resources.settings_font_size
import com.orbin.ui.resources.settings_full_width
import com.orbin.ui.resources.settings_fullscreen_advance
import com.orbin.ui.resources.settings_github
import com.orbin.ui.resources.settings_help
import com.orbin.ui.resources.settings_hidden_patterns
import com.orbin.ui.resources.settings_hide_bars
import com.orbin.ui.resources.settings_hide_buttons
import com.orbin.ui.resources.settings_hide_nsfw
import com.orbin.ui.resources.settings_highlight_new
import com.orbin.ui.resources.settings_history
import com.orbin.ui.resources.settings_image_above_title
import com.orbin.ui.resources.settings_import
import com.orbin.ui.resources.settings_import_theme
import com.orbin.ui.resources.settings_incognito_keyboard
import com.orbin.ui.resources.settings_incognito_tabs
import com.orbin.ui.resources.settings_inline_links
import com.orbin.ui.resources.settings_jump_button
import com.orbin.ui.resources.settings_large_cards
import com.orbin.ui.resources.settings_launch_board
import com.orbin.ui.resources.settings_layout_hint
import com.orbin.ui.resources.settings_link_dns
import com.orbin.ui.resources.settings_live_refresh
import com.orbin.ui.resources.settings_long_press_text
import com.orbin.ui.resources.settings_long_swipe_left
import com.orbin.ui.resources.settings_long_swipe_right
import com.orbin.ui.resources.settings_loop
import com.orbin.ui.resources.settings_mark_op
import com.orbin.ui.resources.settings_mark_read
import com.orbin.ui.resources.settings_mark_read_needs_history
import com.orbin.ui.resources.settings_mute_nsfw
import com.orbin.ui.resources.settings_navigation_style
import com.orbin.ui.resources.settings_new_background
import com.orbin.ui.resources.settings_new_reply_count
import com.orbin.ui.resources.settings_newest_first
import com.orbin.ui.resources.settings_night_end
import com.orbin.ui.resources.settings_night_start
import com.orbin.ui.resources.settings_night_timer
import com.orbin.ui.resources.settings_open_comments
import com.orbin.ui.resources.settings_own_playback
import com.orbin.ui.resources.settings_page_dividers
import com.orbin.ui.resources.settings_peek_media
import com.orbin.ui.resources.settings_pick_engine
import com.orbin.ui.resources.settings_playback
import com.orbin.ui.resources.settings_playback_scope
import com.orbin.ui.resources.settings_post_swipe_1
import com.orbin.ui.resources.settings_post_swipe_2
import com.orbin.ui.resources.settings_post_swipe_3
import com.orbin.ui.resources.settings_post_swipe_vibrate
import com.orbin.ui.resources.settings_post_swipes
import com.orbin.ui.resources.settings_preload_clip
import com.orbin.ui.resources.settings_preload_clips
import com.orbin.ui.resources.settings_preload_images
import com.orbin.ui.resources.settings_preload_thumbnails
import com.orbin.ui.resources.settings_privacy
import com.orbin.ui.resources.settings_privacy_screen
import com.orbin.ui.resources.settings_private_files
import com.orbin.ui.resources.settings_quote_previews
import com.orbin.ui.resources.settings_reading
import com.orbin.ui.resources.settings_release_body
import com.orbin.ui.resources.settings_release_notes
import com.orbin.ui.resources.settings_remove_site
import com.orbin.ui.resources.settings_reply_font
import com.orbin.ui.resources.settings_reply_swipe_1
import com.orbin.ui.resources.settings_reply_swipe_2
import com.orbin.ui.resources.settings_reply_swipe_3
import com.orbin.ui.resources.settings_reply_swipe_vibrate
import com.orbin.ui.resources.settings_reply_swipes
import com.orbin.ui.resources.settings_reset_playback
import com.orbin.ui.resources.settings_save_history
import com.orbin.ui.resources.settings_save_search_history
import com.orbin.ui.resources.settings_save_theme
import com.orbin.ui.resources.settings_search
import com.orbin.ui.resources.settings_session_history
import com.orbin.ui.resources.settings_share_theme
import com.orbin.ui.resources.settings_sharp_previews
import com.orbin.ui.resources.settings_short_swipe_left
import com.orbin.ui.resources.settings_short_swipe_right
import com.orbin.ui.resources.settings_show_albums
import com.orbin.ui.resources.settings_show_author
import com.orbin.ui.resources.settings_show_gifs
import com.orbin.ui.resources.settings_show_hide
import com.orbin.ui.resources.settings_show_images
import com.orbin.ui.resources.settings_show_save
import com.orbin.ui.resources.settings_show_saved_tab
import com.orbin.ui.resources.settings_show_share
import com.orbin.ui.resources.settings_show_text
import com.orbin.ui.resources.settings_show_videos
import com.orbin.ui.resources.settings_single_line_titles
import com.orbin.ui.resources.settings_site_added
import com.orbin.ui.resources.settings_site_address
import com.orbin.ui.resources.settings_site_already
import com.orbin.ui.resources.settings_site_blocked
import com.orbin.ui.resources.settings_site_built_in
import com.orbin.ui.resources.settings_site_credentials
import com.orbin.ui.resources.settings_site_empty
import com.orbin.ui.resources.settings_site_invalid
import com.orbin.ui.resources.settings_site_ip
import com.orbin.ui.resources.settings_site_local
import com.orbin.ui.resources.settings_site_not_board
import com.orbin.ui.resources.settings_site_not_https
import com.orbin.ui.resources.settings_site_onion
import com.orbin.ui.resources.settings_site_port
import com.orbin.ui.resources.settings_site_redirected
import com.orbin.ui.resources.settings_site_save_failed
import com.orbin.ui.resources.settings_site_unknown
import com.orbin.ui.resources.settings_site_unreachable
import com.orbin.ui.resources.settings_sites
import com.orbin.ui.resources.settings_start_muted
import com.orbin.ui.resources.settings_sticky_threads
import com.orbin.ui.resources.settings_strict_dns
import com.orbin.ui.resources.settings_swipe_anywhere
import com.orbin.ui.resources.settings_swipe_sensitivity
import com.orbin.ui.resources.settings_swipe_to_hide
import com.orbin.ui.resources.settings_swipe_to_return
import com.orbin.ui.resources.settings_swipe_to_return_dim
import com.orbin.ui.resources.settings_tablet_columns
import com.orbin.ui.resources.settings_text_preview_border
import com.orbin.ui.resources.settings_text_size
import com.orbin.ui.resources.settings_theme
import com.orbin.ui.resources.settings_theme_code
import com.orbin.ui.resources.settings_theme_code_hint
import com.orbin.ui.resources.settings_theme_imported
import com.orbin.ui.resources.settings_theme_invalid
import com.orbin.ui.resources.settings_theme_name
import com.orbin.ui.resources.settings_theme_saved
import com.orbin.ui.resources.settings_thick_divider
import com.orbin.ui.resources.settings_thread_layout
import com.orbin.ui.resources.settings_thumb_align_end
import com.orbin.ui.resources.settings_tinted_background
import com.orbin.ui.resources.settings_title
import com.orbin.ui.resources.settings_title_font
import com.orbin.ui.resources.settings_toolbar_quick_return
import com.orbin.ui.resources.settings_transparent_status
import com.orbin.ui.resources.settings_type_indicators
import com.orbin.ui.resources.settings_unfolded_columns
import com.orbin.ui.resources.settings_unreadable
import com.orbin.ui.resources.settings_up_to_date
import com.orbin.ui.resources.settings_update_available
import com.orbin.ui.resources.settings_update_checking
import com.orbin.ui.resources.settings_update_failed
import com.orbin.ui.resources.settings_update_on_launch
import com.orbin.ui.resources.settings_updates
import com.orbin.ui.resources.settings_version
import com.orbin.ui.resources.settings_video_cache_limit
import com.orbin.ui.resources.settings_volume_keys
import com.orbin.ui.resources.settings_your_sites
import com.orbin.ui.resources.ui_back
import org.jetbrains.compose.resources.StringResource

/** Reader-facing sentences. Every [SettingsCopy] has one entry. */
internal object SettingsCopyText {
    private val part0: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.TITLE to Res.string.settings_title,
            SettingsCopy.BACK to Res.string.ui_back,
            SettingsCopy.SEARCH to Res.string.settings_search,
            SettingsCopy.APPEARANCE to Res.string.settings_appearance,
            SettingsCopy.READING to Res.string.settings_reading,
            SettingsCopy.PLAYBACK to Res.string.settings_playback,
            SettingsCopy.PRIVACY to Res.string.settings_privacy,
            SettingsCopy.HISTORY to Res.string.settings_history,
            SettingsCopy.SITES to Res.string.settings_sites,
            SettingsCopy.DATA to Res.string.settings_data,
            SettingsCopy.BACKUP to Res.string.settings_backup,
            SettingsCopy.UPDATES to Res.string.settings_updates,
            SettingsCopy.ABOUT to Res.string.settings_about,
            SettingsCopy.THEME to Res.string.settings_theme,
            SettingsCopy.AMOLED to Res.string.settings_amoled,
            SettingsCopy.AMOLED_SUMMARY to Res.string.settings_amoled_summary,
            SettingsCopy.CATALOG to Res.string.settings_catalog,
            SettingsCopy.SHARP_PREVIEWS to Res.string.settings_sharp_previews,
            SettingsCopy.FEED_LAYOUT to Res.string.settings_feed_layout,
            SettingsCopy.NAVIGATION_STYLE to Res.string.settings_navigation_style,
            SettingsCopy.FAB_ACTION to Res.string.settings_fab_action,
            SettingsCopy.HIDE_BARS to Res.string.settings_hide_bars,
            SettingsCopy.BACK_OPENS_DRAWER to Res.string.settings_back_opens_drawer,
            SettingsCopy.PEEK_MEDIA to Res.string.settings_peek_media,
            SettingsCopy.DIM_SCREEN to Res.string.settings_dim_screen,
            SettingsCopy.CARD_AUTOPLAY to Res.string.settings_card_autoplay,
            SettingsCopy.TINTED_BACKGROUND to Res.string.settings_tinted_background,
            SettingsCopy.NIGHT_TIMER to Res.string.settings_night_timer,
            SettingsCopy.NIGHT_START to Res.string.settings_night_start,
            SettingsCopy.NIGHT_END to Res.string.settings_night_end,
            SettingsCopy.TITLE_FONT to Res.string.settings_title_font,
            SettingsCopy.BODY_FONT to Res.string.settings_body_font,
            SettingsCopy.REPLY_FONT to Res.string.settings_reply_font,
        )
    private val part1: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.SAVE_THEME to Res.string.settings_save_theme,
            SettingsCopy.SHARE_THEME to Res.string.settings_share_theme,
            SettingsCopy.IMPORT_THEME to Res.string.settings_import_theme,
            SettingsCopy.THEME_CODE to Res.string.settings_theme_code,
            SettingsCopy.THEME_CODE_HINT to Res.string.settings_theme_code_hint,
            SettingsCopy.THEME_NAME to Res.string.settings_theme_name,
            SettingsCopy.POST_SWIPES to Res.string.settings_post_swipes,
            SettingsCopy.POST_SWIPE_1 to Res.string.settings_post_swipe_1,
            SettingsCopy.POST_SWIPE_2 to Res.string.settings_post_swipe_2,
            SettingsCopy.POST_SWIPE_3 to Res.string.settings_post_swipe_3,
            SettingsCopy.POST_SWIPE_VIBRATE to Res.string.settings_post_swipe_vibrate,
            SettingsCopy.SWIPE_TO_HIDE to Res.string.settings_swipe_to_hide,
            SettingsCopy.REPLY_SWIPES to Res.string.settings_reply_swipes,
            SettingsCopy.REPLY_SWIPE_1 to Res.string.settings_reply_swipe_1,
            SettingsCopy.REPLY_SWIPE_2 to Res.string.settings_reply_swipe_2,
            SettingsCopy.REPLY_SWIPE_3 to Res.string.settings_reply_swipe_3,
            SettingsCopy.REPLY_SWIPE_VIBRATE to Res.string.settings_reply_swipe_vibrate,
            SettingsCopy.EXPANDED_TOOLBAR to Res.string.settings_expanded_toolbar,
            SettingsCopy.TOOLBAR_QUICK_RETURN to Res.string.settings_toolbar_quick_return,
            SettingsCopy.TRANSPARENT_STATUS to Res.string.settings_transparent_status,
            SettingsCopy.BOTTOM_LABELS to Res.string.settings_bottom_labels,
            SettingsCopy.FONT_SIZE to Res.string.settings_font_size,
            SettingsCopy.CONFIRM_EXIT to Res.string.settings_confirm_exit,
            SettingsCopy.SWIPE_TO_RETURN to Res.string.settings_swipe_to_return,
            SettingsCopy.SWIPE_TO_RETURN_DIM to Res.string.settings_swipe_to_return_dim,
            SettingsCopy.SWIPE_SENSITIVITY to Res.string.settings_swipe_sensitivity,
            SettingsCopy.DATA_SAVING to Res.string.settings_data_saving,
            SettingsCopy.DOWNLOAD_ORGANIZATION to Res.string.settings_download_organization,
            SettingsCopy.IMAGE_ABOVE_TITLE to Res.string.settings_image_above_title,
            SettingsCopy.FULL_WIDTH to Res.string.settings_full_width,
            SettingsCopy.SINGLE_LINE_TITLES to Res.string.settings_single_line_titles,
            SettingsCopy.THUMB_ALIGN_END to Res.string.settings_thumb_align_end,
            SettingsCopy.TYPE_INDICATORS to Res.string.settings_type_indicators,
            SettingsCopy.SHOW_SAVE to Res.string.settings_show_save,
            SettingsCopy.SHOW_HIDE to Res.string.settings_show_hide,
            SettingsCopy.SHOW_SHARE to Res.string.settings_show_share,
            SettingsCopy.HIDE_BUTTONS to Res.string.settings_hide_buttons,
        )
    private val part2: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.THICK_DIVIDER to Res.string.settings_thick_divider,
            SettingsCopy.TEXT_PREVIEW_BORDER to Res.string.settings_text_preview_border,
            SettingsCopy.COLUMNS_PORTRAIT to Res.string.settings_columns_portrait,
            SettingsCopy.COLUMNS_LANDSCAPE to Res.string.settings_columns_landscape,
            SettingsCopy.UNFOLDED_COLUMNS to Res.string.settings_unfolded_columns,
            SettingsCopy.TABLET_COLUMNS to Res.string.settings_tablet_columns,
            SettingsCopy.CATALOG_SORT to Res.string.settings_catalog_sort,
            SettingsCopy.SHOW_AUTHOR to Res.string.settings_show_author,
            SettingsCopy.FEED_SCROLLBAR to Res.string.settings_feed_scrollbar,
            SettingsCopy.NEW_REPLY_COUNT to Res.string.settings_new_reply_count,
            SettingsCopy.PAGE_DIVIDERS to Res.string.settings_page_dividers,
            SettingsCopy.LONG_PRESS_TEXT to Res.string.settings_long_press_text,
            SettingsCopy.SHOW_IMAGES to Res.string.settings_show_images,
            SettingsCopy.SHOW_GIFS to Res.string.settings_show_gifs,
            SettingsCopy.SHOW_ALBUMS to Res.string.settings_show_albums,
            SettingsCopy.SHOW_VIDEOS to Res.string.settings_show_videos,
            SettingsCopy.SHOW_TEXT to Res.string.settings_show_text,
            SettingsCopy.HIDE_NSFW to Res.string.settings_hide_nsfw,
            SettingsCopy.DIM_VIEWED to Res.string.settings_dim_viewed,
            SettingsCopy.INCOGNITO_TABS to Res.string.settings_incognito_tabs,
            SettingsCopy.ANIMATE_TRANSITIONS to Res.string.settings_animate_transitions,
            SettingsCopy.ANIMATE_HIDE to Res.string.settings_animate_hide,
            SettingsCopy.ANIMATE_COLLAPSE to Res.string.settings_animate_collapse,
            SettingsCopy.THREAD_LAYOUT to Res.string.settings_thread_layout,
            SettingsCopy.AUTO_SCROLL to Res.string.settings_auto_scroll,
            SettingsCopy.STICKY_THREADS to Res.string.settings_sticky_threads,
            SettingsCopy.OPEN_COMMENTS to Res.string.settings_open_comments,
            SettingsCopy.NEWEST_FIRST to Res.string.settings_newest_first,
            SettingsCopy.HIGHLIGHT_NEW to Res.string.settings_highlight_new,
            SettingsCopy.NEW_BACKGROUND to Res.string.settings_new_background,
            SettingsCopy.MARK_OP to Res.string.settings_mark_op,
            SettingsCopy.COLORFUL_INDENTS to Res.string.settings_colorful_indents,
            SettingsCopy.QUOTE_PREVIEWS to Res.string.settings_quote_previews,
            SettingsCopy.VOLUME_KEYS to Res.string.settings_volume_keys,
            SettingsCopy.JUMP_BUTTON to Res.string.settings_jump_button,
            SettingsCopy.DELETED_ARCHIVE to Res.string.settings_deleted_archive,
            SettingsCopy.LIVE_REFRESH to Res.string.settings_live_refresh,
        )
    private val part3: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.HIDDEN_PATTERNS to Res.string.settings_hidden_patterns,
            SettingsCopy.FILTER_RULES to Res.string.settings_filter_rules,
            SettingsCopy.MUTE_NSFW to Res.string.settings_mute_nsfw,
            SettingsCopy.INLINE_LINKS to Res.string.settings_inline_links,
            SettingsCopy.EXPANDED_LINKS to Res.string.settings_expanded_links,
            SettingsCopy.CURRENT_SITE to Res.string.settings_current_site,
            SettingsCopy.PLAYBACK_SCOPE to Res.string.settings_playback_scope,
            SettingsCopy.AUTOPLAY to Res.string.settings_autoplay,
            SettingsCopy.START_MUTED to Res.string.settings_start_muted,
            SettingsCopy.LOOP to Res.string.settings_loop,
            SettingsCopy.PRELOAD_CLIP to Res.string.settings_preload_clip,
            SettingsCopy.FULLSCREEN_ADVANCE to Res.string.settings_fullscreen_advance,
            SettingsCopy.OWN_PLAYBACK to Res.string.settings_own_playback,
            SettingsCopy.RESET_PLAYBACK to Res.string.settings_reset_playback,
            SettingsCopy.PRELOAD_THUMBNAILS to Res.string.settings_preload_thumbnails,
            SettingsCopy.PRELOAD_IMAGES to Res.string.settings_preload_images,
            SettingsCopy.PRELOAD_CLIPS to Res.string.settings_preload_clips,
            SettingsCopy.VIDEO_CACHE_LIMIT to Res.string.settings_video_cache_limit,
            SettingsCopy.APP_LOCK to Res.string.settings_app_lock,
            SettingsCopy.PRIVACY_SCREEN to Res.string.settings_privacy_screen,
            SettingsCopy.DNS_PROVIDER to Res.string.settings_dns_provider,
            SettingsCopy.STRICT_DNS to Res.string.settings_strict_dns,
            SettingsCopy.DNS_HINT to Res.string.settings_dns_hint,
            SettingsCopy.DNS_FALLBACK to Res.string.settings_dns_fallback,
            SettingsCopy.DNS_STRICT to Res.string.settings_dns_strict,
            SettingsCopy.PRIVATE_FILES to Res.string.settings_private_files,
            SettingsCopy.ASK_PHOTOS to Res.string.settings_ask_photos,
            SettingsCopy.INCOGNITO_KEYBOARD to Res.string.settings_incognito_keyboard,
            SettingsCopy.SHOW_SAVED_TAB to Res.string.settings_show_saved_tab,
            SettingsCopy.SAVE_HISTORY to Res.string.settings_save_history,
            SettingsCopy.SAVE_SEARCH_HISTORY to Res.string.settings_save_search_history,
            SettingsCopy.SESSION_HISTORY to Res.string.settings_session_history,
            SettingsCopy.MARK_READ to Res.string.settings_mark_read,
            SettingsCopy.MARK_READ_NEEDS_HISTORY to Res.string.settings_mark_read_needs_history,
            SettingsCopy.YOUR_SITES to Res.string.settings_your_sites,
        )
    private val part4: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.SITE_ADDRESS to Res.string.settings_site_address,
            SettingsCopy.ADD_SITE to Res.string.settings_add_site,
            SettingsCopy.REMOVE_SITE to Res.string.settings_remove_site,
            SettingsCopy.ADD_AGAIN to Res.string.settings_add_again,
            SettingsCopy.UNREADABLE to Res.string.settings_unreadable,
            SettingsCopy.PICK_ENGINE to Res.string.settings_pick_engine,
            SettingsCopy.CANCEL to Res.string.settings_cancel,
            SettingsCopy.SITE_ADDED to Res.string.settings_site_added,
            SettingsCopy.SITE_BUILT_IN to Res.string.settings_site_built_in,
            SettingsCopy.SITE_ALREADY to Res.string.settings_site_already,
            SettingsCopy.SITE_SAVE_FAILED to Res.string.settings_site_save_failed,
            SettingsCopy.SITE_EMPTY to Res.string.settings_site_empty,
            SettingsCopy.SITE_NOT_HTTPS to Res.string.settings_site_not_https,
            SettingsCopy.SITE_CREDENTIALS to Res.string.settings_site_credentials,
            SettingsCopy.SITE_PORT to Res.string.settings_site_port,
            SettingsCopy.SITE_IP to Res.string.settings_site_ip,
            SettingsCopy.SITE_LOCAL to Res.string.settings_site_local,
            SettingsCopy.SITE_ONION to Res.string.settings_site_onion,
            SettingsCopy.SITE_INVALID to Res.string.settings_site_invalid,
            SettingsCopy.SITE_BLOCKED to Res.string.settings_site_blocked,
            SettingsCopy.SITE_REDIRECTED to Res.string.settings_site_redirected,
            SettingsCopy.SITE_NOT_BOARD to Res.string.settings_site_not_board,
            SettingsCopy.SITE_UNREACHABLE to Res.string.settings_site_unreachable,
            SettingsCopy.SITE_UNKNOWN to Res.string.settings_site_unknown,
            SettingsCopy.ENGINE_VICHAN to Res.string.settings_engine_vichan,
            SettingsCopy.ENGINE_LYNXCHAN to Res.string.settings_engine_lynxchan,
            SettingsCopy.ENGINE_TINYIB to Res.string.settings_engine_tinyib,
            SettingsCopy.ENGINE_FOURCHAN to Res.string.settings_engine_fourchan,
            SettingsCopy.ENGINE_WAKABA to Res.string.settings_engine_wakaba,
            SettingsCopy.ENGINE_OTHER to Res.string.settings_engine_other,
            SettingsCopy.DEEP_SCAN to Res.string.settings_deep_scan,
            SettingsCopy.CLEAR_ACTIVITY to Res.string.settings_clear_activity,
            SettingsCopy.CLEAR_DOWNLOADS to Res.string.settings_clear_downloads,
            SettingsCopy.CLEAR_MEDIA to Res.string.settings_clear_media,
            SettingsCopy.CLEAR_IMAGES to Res.string.settings_clear_images,
            SettingsCopy.CLEAR_VIDEO to Res.string.settings_clear_video,
        )
    private val part5: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.EXPORT to Res.string.settings_export,
            SettingsCopy.IMPORT to Res.string.settings_import,
            SettingsCopy.CLOUD_ENABLE to Res.string.settings_cloud_enable,
            SettingsCopy.CLOUD_NOW to Res.string.settings_cloud_now,
            SettingsCopy.CLOUD_DELETE to Res.string.settings_cloud_delete,
            SettingsCopy.BACKUP_EXPORTED to Res.string.settings_backup_exported,
            SettingsCopy.BACKUP_FAILED to Res.string.settings_backup_failed,
            SettingsCopy.BACKUP_IMPORTED to Res.string.settings_backup_imported,
            SettingsCopy.BACKUP_INVALID to Res.string.settings_backup_invalid,
            SettingsCopy.UPDATE_ON_LAUNCH to Res.string.settings_update_on_launch,
            SettingsCopy.CHECK_UPDATES to Res.string.settings_check_updates,
            SettingsCopy.UP_TO_DATE to Res.string.settings_up_to_date,
            SettingsCopy.UPDATE_AVAILABLE to Res.string.settings_update_available,
            SettingsCopy.UPDATE_CHECKING to Res.string.settings_update_checking,
            SettingsCopy.UPDATE_FAILED to Res.string.settings_update_failed,
            SettingsCopy.VERSION to Res.string.settings_version,
            SettingsCopy.RELEASE_NOTES to Res.string.settings_release_notes,
            SettingsCopy.RELEASE_BODY to Res.string.settings_release_body,
            SettingsCopy.LAUNCH_BOARD to Res.string.settings_launch_board,
            SettingsCopy.SWIPE_ANYWHERE to Res.string.settings_swipe_anywhere,
            SettingsCopy.COMPACT_ROWS to Res.string.settings_compact_rows,
            SettingsCopy.LARGE_CARDS to Res.string.settings_large_cards,
            SettingsCopy.COMMENT_THEME to Res.string.settings_comment_theme,
            SettingsCopy.TEXT_SIZE to Res.string.settings_text_size,
            SettingsCopy.SHORT_SWIPE_RIGHT to Res.string.settings_short_swipe_right,
            SettingsCopy.LONG_SWIPE_RIGHT to Res.string.settings_long_swipe_right,
            SettingsCopy.SHORT_SWIPE_LEFT to Res.string.settings_short_swipe_left,
            SettingsCopy.LONG_SWIPE_LEFT to Res.string.settings_long_swipe_left,
            SettingsCopy.CLEARED to Res.string.settings_cleared,
            SettingsCopy.CLEAR_FAILED to Res.string.settings_clear_failed,
            SettingsCopy.THEME_SAVED to Res.string.settings_theme_saved,
            SettingsCopy.THEME_IMPORTED to Res.string.settings_theme_imported,
            SettingsCopy.THEME_INVALID to Res.string.settings_theme_invalid,
            SettingsCopy.CONFIRM_AGAIN to Res.string.settings_confirm_again,
        )
    private val part6: Map<SettingsCopy, StringResource> =
        mapOf(
            SettingsCopy.LAYOUT_HINT to Res.string.settings_layout_hint,
            SettingsCopy.HELP to Res.string.settings_help,
            SettingsCopy.GITHUB to Res.string.settings_github,
            SettingsCopy.LINK_DNS to Res.string.settings_link_dns,
            SettingsCopy.CLEAR_INCOMPLETE to Res.string.settings_clear_incomplete,
            SettingsCopy.CLEAR_NAME_HISTORY to Res.string.settings_clear_name_history,
            SettingsCopy.CLEAR_NAME_MEMORY to Res.string.settings_clear_name_memory,
            SettingsCopy.CLEAR_NAME_SEARCH to Res.string.settings_clear_name_search,
            SettingsCopy.CLEAR_NAME_WEB to Res.string.settings_clear_name_web,
            SettingsCopy.CLEAR_NAME_IMAGES to Res.string.settings_clear_name_images,
            SettingsCopy.CLEAR_NAME_VIDEOS to Res.string.settings_clear_name_videos,
            SettingsCopy.CLEAR_NAME_DEVICE to Res.string.settings_clear_name_device,
        )

    private val all: Map<SettingsCopy, StringResource> = part0 + part1 + part2 + part3 + part4 + part5 + part6

    fun resource(copy: SettingsCopy): StringResource = all.getValue(copy)

    fun coversEveryKey(): Boolean = SettingsCopy.entries.all { it in all }
}
