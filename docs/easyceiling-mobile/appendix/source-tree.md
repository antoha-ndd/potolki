# Приложение A. Дерево исходников Dart

Всего путей: **1001**. Источник — строковые литералы `package:easyceiling_draw_client/...` в `libapp.so` (release AOT). Это реальные пути файлов проекта, а не реконструкция по именам классов.

| Группа | Файлов |
|---|---:|
| `features/new_drawing` | 180 |
| `core/services` | 159 |
| `features/ai_imagine` | 118 |
| `core/widgets` | 62 |
| `core/models` | 50 |
| `features/deepceiling` | 49 |
| `features/orders` | 35 |
| `core/documents` | 32 |
| `features/chats` | 27 |
| `core/reminders` | 25 |
| `core/repositories` | 25 |
| `features/document_templates` | 25 |
| `core/blocs` | 16 |
| `core/directory` | 15 |
| `features/texture_directory` | 14 |
| `utils` | 14 |
| `features/production` | 13 |
| `features/document_hub` | 12 |
| `core/layout` | 11 |
| `features/magic_eraser` | 11 |
| `features/product_directory` | 10 |
| `core/local_db` | 9 |
| `core/pricing` | 8 |
| `features/companies` | 8 |
| `features/auth` | 7 |
| `features/home` | 7 |
| `core/orders` | 6 |
| `features/tasks` | 6 |
| `core/local_store` | 5 |
| `core/utils` | 5 |
| `core/telemetry` | 4 |
| `core/theme` | 4 |
| `features/notifications` | 3 |
| `(root)` | 2 |
| `core/clock` | 2 |
| `core/router` | 2 |
| `features/directory_pricing` | 2 |
| `features/directory_settings` | 2 |
| `features/onboarding` | 2 |
| `features/profile` | 2 |
| `features/settings` | 2 |
| `features/shared` | 2 |
| `features/support` | 2 |
| `features/error` | 1 |
| `features/invitations` | 1 |
| `features/requisites` | 1 |
| `features/splash` | 1 |
| `features/trash` | 1 |
| `features/update` | 1 |

## Полный список

### (root)

```
main.dart
service_locator.dart
```

### core/blocs

```
core/blocs/app_version/app_version_cubit.dart
core/blocs/auth/auth_bloc.dart
core/blocs/auth/auth_event.dart
core/blocs/auth/auth_local_data_wiper.dart
core/blocs/auth/auth_local_snapshot_merge.dart
core/blocs/auth/auth_logout_recovery.dart
core/blocs/auth/auth_logout_wipe_plan.dart
core/blocs/auth/auth_session_rules.dart
core/blocs/auth/auth_state.dart
core/blocs/data_preloader/data_preloader_bloc.dart
core/blocs/data_preloader/data_preloader_event.dart
core/blocs/data_preloader/data_preloader_state.dart
core/blocs/device_clock/device_clock_cubit.dart
core/blocs/trial_access/trial_access.dart
core/blocs/trial_access/trial_access_cubit.dart
core/blocs/trial_access/trial_access_state.dart
```

### core/clock

```
core/clock/device_clock_offset.dart
core/clock/write_clock.dart
```

### core/directory

```
core/directory/catalog_scope.dart
core/directory/directory_catalog_context.dart
core/directory/directory_catalog_sort.dart
core/directory/directory_data_settings.dart
core/directory/directory_data_settings_navigation.dart
core/directory/directory_display_filter.dart
core/directory/directory_list_section_header.dart
core/directory/directory_profile_settings.dart
core/directory/directory_search_history.dart
core/directory/directory_search_recommendations.dart
core/directory/directory_settings_context.dart
core/directory/directory_settings_reconcile.dart
core/directory/directory_settings_storage_key.dart
core/directory/directory_settings_view.dart
core/directory/directory_settings_view_resolver.dart
```

### core/documents

```
core/documents/docx/document_line_edit.dart
core/documents/docx/document_quill_converter.dart
core/documents/docx/document_quill_line_metadata.dart
core/documents/docx/docx_ast_repair.dart
core/documents/docx/docx_export.dart
core/documents/docx/docx_layout_patch.dart
core/documents/docx/docx_theme_color_codec.dart
core/documents/docx/empty_docx_factory.dart
core/documents/fidelity/document_block_style.dart
core/documents/fidelity/document_block_style_codec.dart
core/documents/fidelity/document_display_font.dart
core/documents/fidelity/document_run_style.dart
core/documents/fidelity/document_run_style_codec.dart
core/documents/fidelity/xlsx_preserved_cell_style.dart
core/documents/xlsx/xlsx_archive_context.dart
core/documents/xlsx/xlsx_baseline_patcher.dart
core/documents/xlsx/xlsx_cell_codec.dart
core/documents/xlsx/xlsx_dimension_codec.dart
core/documents/xlsx/xlsx_excel_adapter.dart
core/documents/xlsx/xlsx_formula_bar.dart
core/documents/xlsx/xlsx_merge_export.dart
core/documents/xlsx/xlsx_rich_text_codec.dart
core/documents/xlsx/xlsx_sheet_cell_index.dart
core/documents/xlsx/xlsx_sheet_data_clone.dart
core/documents/xlsx/xlsx_strike_font_patch.dart
core/documents/xlsx/xlsx_style_codec.dart
core/documents/xlsx/xlsx_styles_xml_codec.dart
core/documents/xlsx/xlsx_workbook.dart
core/documents/xlsx/xlsx_workbook_snapshot.dart
core/documents/xlsx/xlsx_workbook_styles.dart
core/documents/xlsx/xlsx_worksheet_merge_patch.dart
core/documents/xlsx/xlsx_worksheet_style_index.dart
```

### core/layout

```
core/layout/app_layout_accessibility.dart
core/layout/app_layout_adaptive_thresholds.dart
core/layout/app_layout_config.dart
core/layout/app_layout_content_form.dart
core/layout/app_layout_navigation.dart
core/layout/app_layout_scale.dart
core/layout/app_layout_spacing.dart
core/layout/app_layout_text.dart
core/layout/app_layout_visual_variant.dart
core/layout/app_theme_colors.dart
core/layout/breakpoints.dart
```

### core/local_db

```
core/local_db/app_database.dart
core/local_db/app_database.g.dart
core/local_db/chat_message_local_lookup.dart
core/local_db/firestore_payload_codec.dart
core/local_db/firestore_payload_decode_isolate.dart
core/local_db/local_sqlite_files_io.dart
core/local_db/local_sync_mirror.dart
core/local_db/scope_materializer.dart
core/local_db/synced_doc_index.dart
```

### core/local_store

```
core/local_store/app_local_store.dart
core/local_store/local_cache_recovery.dart
core/local_store/local_store_keys.dart
core/local_store/local_store_migration_report.dart
core/local_store/local_store_migrator.dart
```

### core/models

```
core/models/ai_ceiling_transform_prompt.dart
core/models/app_version_info.dart
core/models/ceiling_ai_generation_model.dart
core/models/ceiling_measurement_type.dart
core/models/ceiling_model.dart
core/models/ceiling_photo_model.dart
core/models/ceiling_product_model.dart
core/models/ceiling_texture_model.dart
core/models/ceiling_transfer_media_update.dart
core/models/chat/chat_attachment.dart
core/models/chat/chat_ids.dart
core/models/chat/chat_media_item.dart
core/models/chat/chat_member_model.dart
core/models/chat/chat_message_model.dart
core/models/chat/chat_model.dart
core/models/chat/task_assignee_reminder.dart
core/models/chat/task_color.dart
core/models/chat/task_model.dart
core/models/chat/task_priority.dart
core/models/company_membership_model.dart
core/models/company_model.dart
core/models/country_codes_for_data_parsing.dart
core/models/device_info_model.dart
core/models/directory_favorite_model.dart
core/models/document_format.dart
core/models/document_template_model.dart
core/models/document_template_scope.dart
core/models/general_discount.dart
core/models/global_data_override_model.dart
core/models/invitation_model.dart
core/models/manufacturer_model.dart
core/models/order_model.dart
core/models/order_ownership_transfer_tree.dart
core/models/order_payment_item.dart
core/models/order_payment_method.dart
core/models/order_status.dart
core/models/order_status_history_entry.dart
core/models/product_category_model.dart
core/models/product_model.dart
core/models/production_manufacturer_ids.dart
core/models/production_manufacturer_model.dart
core/models/production_status_notification_scope.dart
core/models/requisites_model.dart
core/models/requisites_scope.dart
core/models/texture_catalog_model.dart
core/models/texture_color_model.dart
core/models/texture_model.dart
core/models/user_device_model.dart
core/models/user_model.dart
core/models/user_notification_model.dart
```

### core/orders

```
core/orders/order_list_query.dart
core/orders/order_payment_list_kind.dart
core/orders/order_payment_summary.dart
core/orders/order_schedule_index.dart
core/orders/order_search_profile_settings.dart
core/orders/order_search_settings_navigation.dart
```

### core/pricing

```
core/pricing/pricing_batch_models.dart
core/pricing/pricing_batch_navigation.dart
core/pricing/pricing_batch_service.dart
core/pricing/pricing_field_calculator.dart
core/pricing/pricing_override_merger.dart
core/pricing/pricing_percent_math.dart
core/pricing/pricing_scope_resolver.dart
core/pricing/pricing_wizard_models.dart
```

### core/reminders

```
core/reminders/company_push_copy.dart
core/reminders/fcm_push_service.dart
core/reminders/firestore_remote_reminder_scheduler.dart
core/reminders/local_notification_queue.dart
core/reminders/local_reminder_hub.dart
core/reminders/local_reminder_inbox.dart
core/reminders/local_reminder_planner.dart
core/reminders/notification_deep_link.dart
core/reminders/notification_foreground_gate.dart
core/reminders/notification_history_open.dart
core/reminders/notification_open_resolver.dart
core/reminders/order_reminder_config.dart
core/reminders/order_reminder_config_store.dart
core/reminders/order_reminder_coordinator.dart
core/reminders/reminder_event_kind.dart
core/reminders/reminder_notification_copy.dart
core/reminders/reminder_offset_preset.dart
core/reminders/reminder_permission_service.dart
core/reminders/reminder_preferences.dart
core/reminders/reminder_preferences_store.dart
core/reminders/reminder_schedule_summary.dart
core/reminders/remote_reminder_scheduler.dart
core/reminders/task_reminder_coordinator.dart
core/reminders/task_reminder_slots.dart
core/reminders/task_remote_reminder_sync.dart
```

### core/repositories

```
core/repositories/app_version_repository.dart
core/repositories/base_repository.dart
core/repositories/ceiling_product_repository.dart
core/repositories/ceiling_repository.dart
core/repositories/ceiling_texture_repository.dart
core/repositories/chat_media_repository.dart
core/repositories/chat_member_repository.dart
core/repositories/chat_message_repository.dart
core/repositories/chat_repository.dart
core/repositories/company_repository.dart
core/repositories/directory_favorite_repository.dart
core/repositories/document_template_repository.dart
core/repositories/global_data_override_repository.dart
core/repositories/invitation_repository.dart
core/repositories/manufacturer_repository.dart
core/repositories/order_repository.dart
core/repositories/product_category_repository.dart
core/repositories/product_repository.dart
core/repositories/production_manufacturer_repository.dart
core/repositories/task_repository.dart
core/repositories/texture_catalog_repository.dart
core/repositories/texture_color_repository.dart
core/repositories/texture_repository.dart
core/repositories/user_notification_repository.dart
core/repositories/user_repository.dart
```

### core/router

```
core/router/app_router.dart
core/router/auth_startup_redirect.dart
```

### core/services

```
core/services/account_deletion_service.dart
core/services/account_profile_integrity_debug_service.dart
core/services/app_version_service.dart
core/services/audio_cache/app_voice_cache_manager.dart
core/services/auth_account_lookup.dart
core/services/auto_estimate_service.dart
core/services/boot_diagnostics_session.dart
core/services/boot_diagnostics_uploader.dart
core/services/catalog_sync/catalog_remote.dart
core/services/catalog_sync/catalog_sync_plan.dart
core/services/catalog_sync/collection_snapshot_sync.dart
core/services/catalog_sync/firestore_catalog_remote.dart
core/services/catalog_sync/firestore_document_catalog_remote.dart
core/services/catalog_sync/linked_document_delta_sync.dart
core/services/catalog_sync/owner_scope_keys.dart
core/services/ceiling_drawing_seam_patch.dart
core/services/ceiling_estimate_price_writer.dart
core/services/ceiling_estimate_totals.dart
core/services/ceiling_name_templates_service.dart
core/services/ceiling_order_status_memory.dart
core/services/ceiling_order_status_sync.dart
core/services/ceiling_write_scope.dart
core/services/chat/chat_attachment_classify.dart
core/services/chat/chat_attachment_storage_rules.dart
core/services/chat/chat_bootstrap_service.dart
core/services/chat/chat_bubble_style.dart
core/services/chat/chat_edit_rules.dart
core/services/chat/chat_file_display.dart
core/services/chat/chat_finalize_rules.dart
core/services/chat/chat_forward_rules.dart
core/services/chat/chat_image_send_compress.dart
core/services/chat/chat_lifecycle_service.dart
core/services/chat/chat_media_rules.dart
core/services/chat/chat_membership_service.dart
core/services/chat/chat_mention_rules.dart
core/services/chat/chat_message_service.dart
core/services/chat/chat_participant_ref.dart
core/services/chat/chat_photo_layout.dart
core/services/chat/chat_pipeline_rules.dart
core/services/chat/chat_preview_label.dart
core/services/chat/chat_push_pending_store.dart
core/services/chat/chat_system_notices.dart
core/services/chat/order_chat_search.dart
core/services/chat/task_service.dart
core/services/chat_messages_stats_debug_service.dart
core/services/company_access_probe.dart
core/services/company_scope_janitor.dart
core/services/contact_launcher.dart
core/services/debug_broadcast_contract_template_service.dart
core/services/debug_company_wipe_service.dart
core/services/debug_hide_manufacturer_batch_service.dart
core/services/delta_sync/ceiling_drawing_preserve_plan.dart
core/services/delta_sync/delta_sync_handle.dart
core/services/delta_sync/directory_country_change_plan.dart
core/services/delta_sync/directory_country_prune_plan.dart
core/services/delta_sync/directory_query_plan.dart
core/services/delta_sync/sync_lifecycle.dart
core/services/delta_sync/sync_trace.dart
core/services/device/device_export_service.dart
core/services/device_identity.dart
core/services/device_info_service.dart
core/services/directory_data_settings_service.dart
core/services/directory_search_history_service.dart
core/services/documents/app_document_template_cache_manager.dart
core/services/documents/document_storage_service.dart
core/services/documents/document_template_content_resolver.dart
core/services/documents/document_template_disk_cache.dart
core/services/documents/document_template_download_queue.dart
core/services/documents/document_template_fill_service.dart
core/services/documents/document_template_isolate.dart
core/services/documents/document_template_pdf_exporter.dart
core/services/documents/document_template_pdf_isolate.dart
core/services/documents/document_template_scope_key.dart
core/services/documents/document_template_service.dart
core/services/documents/document_template_session_cache.dart
core/services/documents/document_template_warmup_service.dart
core/services/ec_file_service.dart
core/services/ec_share_service.dart
core/services/email_api_service.dart
core/services/firestore_runtime_settings.dart
core/services/general_discount_policy.dart
core/services/general_discount_service.dart
core/services/global_texture_shrinkage_batch_service.dart
core/services/image_cache/app_image_cache_manager.dart
core/services/image_cache/cover_resize_image.dart
core/services/laser_ruler/bosch_adapter.dart
core/services/laser_ruler/composite_adapter.dart
core/services/laser_ruler/condtrol_adapter.dart
core/services/laser_ruler/generic_uart_adapter.dart
core/services/laser_ruler/generic_uart_profile.dart
core/services/laser_ruler/laser_ble_device_registry.dart
core/services/laser_ruler/laser_ble_gatt.dart
core/services/laser_ruler/laser_ble_log.dart
core/services/laser_ruler/laser_ble_op_queue.dart
core/services/laser_ruler/laser_ble_permissions.dart
core/services/laser_ruler/laser_ruler_adapter.dart
core/services/laser_ruler/laser_ruler_service.dart
core/services/laser_ruler/leica_adapter.dart
core/services/lead_source_templates_service.dart
core/services/legal_agreements_service.dart
core/services/local_catalog_rebuild_plan.dart
core/services/local_catalog_rebuild_service.dart
core/services/migration/migration_service.dart
core/services/migration/profile_migration_decision.dart
core/services/migration/profile_migration_resolver.dart
core/services/migration/remaining_orders_migration_service.dart
core/services/migration/transformers/ceiling_transformer.dart
core/services/migration/transformers/order_transformer.dart
core/services/migration/transformers/user_transformer.dart
core/services/mobile_order_api_service.dart
core/services/network_retry.dart
core/services/new_users_stats_debug_service.dart
core/services/oauth_service.dart
core/services/offline_write_flush_plan.dart
core/services/offline_write_reconciler.dart
core/services/order_copy_service.dart
core/services/order_numbering_resolver.dart
core/services/order_numbering_service.dart
core/services/order_numbering_ui.dart
core/services/order_ownership_transfer_media_service.dart
core/services/pdf/pdf_safe_image_bytes.dart
core/services/photo/camera_capture_session.dart
core/services/photo/catalog_photo_compressor.dart
core/services/photo/catalog_photo_orphans.dart
core/services/photo/ceiling_photo_persistence_service.dart
core/services/photo/deferred_photo_upload_service.dart
core/services/photo/lost_photo_recovery_service.dart
core/services/photo/pending_ceiling_photo_pick.dart
core/services/photo/photo_gesture_crop.dart
core/services/photo/photo_picker_service.dart
core/services/photo/photo_storage_service.dart
core/services/photo/source_image_fit_processor.dart
core/services/product_directory_copy_to_company_service.dart
core/services/production/production_manufacturer_link_access.dart
core/services/production/production_manufacturer_local_store.dart
core/services/production/production_manufacturer_qr.dart
core/services/production/production_manufacturer_sync_plan.dart
core/services/production/production_owner_code.dart
core/services/production/production_send_request.dart
core/services/registration_country_location_service.dart
core/services/search_service.dart
core/services/server_commit.dart
core/services/server_reachability.dart
core/services/storage_cache/app_storage_file_cache.dart
core/services/storage_cache/bounded_storage_file_service.dart
core/services/storage_cache/storage_cache_gate.dart
core/services/storage_cache/storage_cache_guard.dart
core/services/storage_outbox/storage_delete_retry_queue.dart
core/services/storage_outbox/storage_outbox_ceiling.dart
core/services/storage_outbox/storage_outbox_chat.dart
core/services/storage_outbox/storage_outbox_chat_order.dart
core/services/storage_outbox/storage_outbox_job.dart
core/services/storage_outbox/storage_outbox_service.dart
core/services/storage_upload_waiter.dart
core/services/texture_directory_copy_to_company_service.dart
core/services/tracked_write_batch.dart
core/services/trial_access_service.dart
core/services/user_data_integrity_debug_service.dart
core/services/user_orders_preview_debug_service.dart
```

### core/telemetry

```
core/telemetry/crash_report_policy.dart
core/telemetry/firebase_performance_interceptor.dart
core/telemetry/firebase_telemetry.dart
core/telemetry/performance_http_url.dart
```

### core/theme

```
core/theme/app_theme.dart
core/theme/drawing_canvas_theme.dart
core/theme/theme_extensions.dart
core/theme/typography_extensions.dart
```

### core/utils

```
core/utils/auth_country_codes_for_data.dart
core/utils/debouncer.dart
core/utils/firestore_email_lookup.dart
core/utils/firestore_value_utils.dart
core/utils/sale_multiplicity.dart
```

### core/widgets

```
core/widgets/adaptive_navigation_rail_column.dart
core/widgets/animated_blueprint_background.dart
core/widgets/app_action_sheet.dart
core/widgets/app_button_label.dart
core/widgets/app_cover_image.dart
core/widgets/app_file_badge.dart
core/widgets/app_leading_title_row.dart
core/widgets/app_navigation_list_card.dart
core/widgets/app_outline_search_field.dart
core/widgets/app_permission_dialog.dart
core/widgets/app_popup_menu.dart
core/widgets/app_storage_network_image.dart
core/widgets/app_surface_card.dart
core/widgets/auth_flow_layout.dart
core/widgets/auth_scroll_view.dart
core/widgets/background_loading_bar.dart
core/widgets/blocking_progress_dialog.dart
core/widgets/bundle_hero_photo_collage.dart
core/widgets/carousel_dot_indicator.dart
core/widgets/carousel_navigation_bar.dart
core/widgets/catalog_pending.dart
core/widgets/company_avatar.dart
core/widgets/content_scroll_view.dart
core/widgets/country_picker_dialog.dart
core/widgets/currency_picker_dialog.dart
core/widgets/device_clock_skew_banner.dart
core/widgets/directory_copy_online_only_info_banner.dart
core/widgets/directory_favorite_button.dart
core/widgets/directory_search_history_chips.dart
core/widgets/directory_search_recommendations_list_screen.dart
core/widgets/directory_search_recommendations_panel.dart
core/widgets/directory_search_screen_header.dart
core/widgets/directory_search_screen_layout.dart
core/widgets/directory_thumbnail.dart
core/widgets/editable_catalog_photo_carousel.dart
core/widgets/editable_photo_tile.dart
core/widgets/email_verification_banner.dart
core/widgets/general_discount_editor.dart
core/widgets/keyboard/app_keyboard.dart
core/widgets/local_persistence_guard.dart
core/widgets/lost_photo_recovery_binder.dart
core/widgets/manufacturer_logo.dart
core/widgets/manufacturer_website_link_chip.dart
core/widgets/multi_country_picker_dialog.dart
core/widgets/person_list_card.dart
core/widgets/person_picker_sheet.dart
core/widgets/photo_carousel_dots.dart
core/widgets/photo_carousel_thumbnail.dart
core/widgets/photo_notice.dart
core/widgets/photo_source_sheet.dart
core/widgets/photo_viewer/app_fullscreen_photo.dart
core/widgets/photo_viewer/app_photo_viewer.dart
core/widgets/photo_viewer/app_photo_viewer_chrome.dart
core/widgets/pinned_form_action_bar.dart
core/widgets/placeholder_mark.dart
core/widgets/save_before_pop.dart
core/widgets/square_swipe_actions_cell.dart
core/widgets/storage_upload_progress_overlay.dart
core/widgets/swipe_action_button.dart
core/widgets/task_color_icon.dart
core/widgets/user_avatar.dart
core/widgets/zoomable_pdf_preview.dart
```

### features/ai_imagine

```
features/ai_imagine/bloc/ai_imagine_bloc.dart
features/ai_imagine/bloc/ai_imagine_event.dart
features/ai_imagine/bloc/ai_imagine_state.dart
features/ai_imagine/config/ai_imagine_config.dart
features/ai_imagine/data/ai_constructor_engine.dart
features/ai_imagine/data/ai_constructor_payload_builder.dart
features/ai_imagine/data/ai_constructor_session.dart
features/ai_imagine/data/ai_generation_job_runner.dart
features/ai_imagine/data/ai_imagine_api_client.dart
features/ai_imagine/data/ai_imagine_api_locale.dart
features/ai_imagine/data/ai_imagine_billing_context.dart
features/ai_imagine/data/ai_imagine_dio_errors.dart
features/ai_imagine/data/ai_imagine_jwt_util.dart
features/ai_imagine/data/ai_imagine_module.dart
features/ai_imagine/data/ai_imagine_network_retry.dart
features/ai_imagine/data/ai_imagine_room_photo_cache.dart
features/ai_imagine/data/ai_imagine_session_cleaner.dart
features/ai_imagine/data/ai_imagine_token_holder.dart
features/ai_imagine/data/ai_imagine_token_storage.dart
features/ai_imagine/data/ai_remote_history_mapper.dart
features/ai_imagine/data/ai_room_markup_strokes.dart
features/ai_imagine/data/models/ai_constructor_local_models.dart
features/ai_imagine/data/models/ai_draw_stroke.dart
features/ai_imagine/data/models/ai_generation_job.dart
features/ai_imagine/data/models/ai_generation_request_record.dart
features/ai_imagine/data/models/ai_imagine_billing_models.dart
features/ai_imagine/data/models/ai_imagine_catalog_models.dart
features/ai_imagine/data/models/ai_imagine_ceiling_context.dart
features/ai_imagine/data/models/ai_imagine_generation_models.dart
features/ai_imagine/data/models/ai_imagine_referral_models.dart
features/ai_imagine/data/models/ai_imagine_ui_config_models.dart
features/ai_imagine/data/models/ai_imagine_ui_config_v2_models.dart
features/ai_imagine/data/models/ai_imagine_user_models.dart
features/ai_imagine/data/models/ai_order_ceiling_photo_pick_result.dart
features/ai_imagine/data/models/ai_remote_generation_history_models.dart
features/ai_imagine/data/repositories/ai_imagine_auth_repository.dart
features/ai_imagine/data/repositories/ai_imagine_catalog_repository.dart
features/ai_imagine/data/repositories/ai_imagine_generation_repository.dart
features/ai_imagine/data/repositories/ai_imagine_referral_repository.dart
features/ai_imagine/data/repositories/ai_imagine_team_repository.dart
features/ai_imagine/data/repositories/ai_imagine_ui_config_repository.dart
features/ai_imagine/data/repositories/ai_imagine_user_history_repository.dart
features/ai_imagine/data/services/ai_ceiling_persistence_service.dart
features/ai_imagine/data/services/ai_remote_history_importer.dart
features/ai_imagine/data/services/ceiling_photo_ai_file_resolver.dart
features/ai_imagine/data/storage/ai_imagine_history_store.dart
features/ai_imagine/platform/ai_messenger_launcher.dart
features/ai_imagine/presentation/ai_balance_screen.dart
features/ai_imagine/presentation/ai_catalog_pick_screen.dart
features/ai_imagine/presentation/ai_ceiling_generations_screen.dart
features/ai_imagine/presentation/ai_constructor_flow_screen.dart
features/ai_imagine/presentation/ai_generate_flow_screen.dart
features/ai_imagine/presentation/ai_generation_result_screen.dart
features/ai_imagine/presentation/ai_generation_session_screen.dart
features/ai_imagine/presentation/ai_history_screen.dart
features/ai_imagine/presentation/ai_hub_mode.dart
features/ai_imagine/presentation/ai_imagine_user_messages.dart
features/ai_imagine/presentation/ai_mode_tab_screen.dart
features/ai_imagine/presentation/ai_order_ceiling_photo_picker_screen.dart
features/ai_imagine/presentation/ai_prompt_flow_screen.dart
features/ai_imagine/presentation/ai_referral_screen.dart
features/ai_imagine/presentation/ai_room_photo_markup_screen.dart
features/ai_imagine/presentation/ai_team_invites_screen.dart
features/ai_imagine/presentation/ai_team_report_screen.dart
features/ai_imagine/presentation/ai_team_screen.dart
features/ai_imagine/presentation/constructor/ai_constructor_input_flow.dart
features/ai_imagine/presentation/constructor/constructor_flow_view.dart
features/ai_imagine/presentation/navigation/ai_imagine_navigation.dart
features/ai_imagine/presentation/theme/ai_imagine_layout.dart
features/ai_imagine/presentation/theme/ai_imagine_visual.dart
features/ai_imagine/presentation/widgets/ai_auth_examples_assets.dart
features/ai_imagine/presentation/widgets/ai_auth_examples_marquee_background.dart
features/ai_imagine/presentation/widgets/ai_auth_referral_code_field.dart
features/ai_imagine/presentation/widgets/ai_auth_terms_dialog.dart
features/ai_imagine/presentation/widgets/ai_auth_wait_panel.dart
features/ai_imagine/presentation/widgets/ai_billing_chrome.dart
features/ai_imagine/presentation/widgets/ai_catalog_flow_view.dart
features/ai_imagine/presentation/widgets/ai_ceiling_bind_dialogs.dart
features/ai_imagine/presentation/widgets/ai_ceiling_studio_panel.dart
features/ai_imagine/presentation/widgets/ai_ceiling_visualization_section.dart
features/ai_imagine/presentation/widgets/ai_constructor_color_picker_sheet.dart
features/ai_imagine/presentation/widgets/ai_constructor_custom_inputs.dart
features/ai_imagine/presentation/widgets/ai_constructor_segment_control.dart
features/ai_imagine/presentation/widgets/ai_constructor_step_carousel.dart
features/ai_imagine/presentation/widgets/ai_constructor_value_grid.dart
features/ai_imagine/presentation/widgets/ai_create_home_view.dart
features/ai_imagine/presentation/widgets/ai_experience_scaffold.dart
features/ai_imagine/presentation/widgets/ai_flow_context_bar.dart
features/ai_imagine/presentation/widgets/ai_generation_delete_dialog.dart
features/ai_imagine/presentation/widgets/ai_generation_history_card.dart
features/ai_imagine/presentation/widgets/ai_generation_pipeline_ui.dart
features/ai_imagine/presentation/widgets/ai_generation_result_capabilities.dart
features/ai_imagine/presentation/widgets/ai_generation_result_image_resolver.dart
features/ai_imagine/presentation/widgets/ai_generation_result_view.dart
features/ai_imagine/presentation/widgets/ai_generation_session_view.dart
features/ai_imagine/presentation/widgets/ai_grid_action_card.dart
features/ai_imagine/presentation/widgets/ai_imagine_lifecycle_binder.dart
features/ai_imagine/presentation/widgets/ai_imagine_network_image.dart
features/ai_imagine/presentation/widgets/ai_imagine_shared_widgets.dart
features/ai_imagine/presentation/widgets/ai_orb_loader.dart
features/ai_imagine/presentation/widgets/ai_pending_jobs_section.dart
features/ai_imagine/presentation/widgets/ai_phase_sections.dart
features/ai_imagine/presentation/widgets/ai_photo_markup_canvas.dart
features/ai_imagine/presentation/widgets/ai_prompt_instruction_card.dart
features/ai_imagine/presentation/widgets/ai_room_photo_hero_card.dart
features/ai_imagine/presentation/widgets/ai_room_photo_sheet.dart
features/ai_imagine/presentation/widgets/ai_share_image_dialog.dart
features/ai_imagine/presentation/widgets/ai_stage_base_image_dialog.dart
features/ai_imagine/presentation/widgets/ai_studio_history_section.dart
features/ai_imagine/presentation/widgets/ai_studio_hub_section.dart
features/ai_imagine/presentation/widgets/ai_studio_profile_card.dart
features/ai_imagine/presentation/widgets/ai_text_prompt_dialog.dart
features/ai_imagine/presentation/widgets/ai_wallet_mode_switch.dart
features/ai_imagine/presentation/widgets/ai_workflow_widgets.dart
features/ai_imagine/utils/ai_imagine_source_image_processor.dart
features/ai_imagine/utils/ai_markup_stroke_painter.dart
features/ai_imagine/utils/ai_remote_history_trace.dart
features/ai_imagine/utils/ai_room_markup_overlay_exporter.dart
```

### features/auth

```
features/auth/auth_form_route_args.dart
features/auth/complete_profile_screen_new.dart
features/auth/forgot_password_screen.dart
features/auth/login_screen_new.dart
features/auth/register_screen_new.dart
features/auth/widgets/auth_language_picker.dart
features/auth/widgets/auth_support_button.dart
```

### features/chats

```
features/chats/chat_attachment_actions.dart
features/chats/chat_auth_cleanup.dart
features/chats/chat_display_title.dart
features/chats/chat_forward_picker_screen.dart
features/chats/chat_info_screen.dart
features/chats/chat_outgoing_photo.dart
features/chats/chat_session_app_bar.dart
features/chats/chat_session_controller.dart
features/chats/chat_session_pool.dart
features/chats/chat_session_view.dart
features/chats/chat_timeline_sync.dart
features/chats/chats_inbox_filter.dart
features/chats/chats_inbox_screen.dart
features/chats/chats_tasks_hub_screen.dart
features/chats/widgets/chat_document_preview_screen.dart
features/chats/widgets/chat_file_tile.dart
features/chats/widgets/chat_inbox_card.dart
features/chats/widgets/chat_info_media_pane.dart
features/chats/widgets/chat_mention_picker.dart
features/chats/widgets/chat_office_preview_screen.dart
features/chats/widgets/chat_photo_album.dart
features/chats/widgets/chat_swipe_to_reply.dart
features/chats/widgets/chat_voice_note.dart
features/chats/widgets/chat_voice_now_playing_bar.dart
features/chats/widgets/inbox_filter_bar.dart
features/chats/widgets/marquee_text.dart
features/chats/widgets/task_inbox_card.dart
```

### features/companies

```
features/companies/companies_screen.dart
features/companies/company_detail_screen.dart
features/companies/create_company_screen.dart
features/companies/edit_company_screen.dart
features/companies/invite_user_screen.dart
features/companies/widgets/company_benefits_carousel.dart
features/companies/widgets/company_card.dart
features/companies/widgets/section_header.dart
```

### features/deepceiling

```
features/deepceiling/bloc/sheet_scan_back_plan.dart
features/deepceiling/bloc/sheet_scan_bloc.dart
features/deepceiling/bloc/sheet_scan_cancel_plan.dart
features/deepceiling/bloc/sheet_scan_event.dart
features/deepceiling/bloc/sheet_scan_hit_plan.dart
features/deepceiling/bloc/sheet_scan_import_plan.dart
features/deepceiling/bloc/sheet_scan_length_plan.dart
features/deepceiling/bloc/sheet_scan_state.dart
features/deepceiling/bloc/sheet_scan_types.dart
features/deepceiling/bloc/sheet_scan_undo_stack.dart
features/deepceiling/bloc/sheet_scan_viewport_plan.dart
features/deepceiling/config/deepceiling_config.dart
features/deepceiling/data/deepceiling_account_email.dart
features/deepceiling/data/deepceiling_api_client.dart
features/deepceiling/data/deepceiling_api_contract.dart
features/deepceiling/data/deepceiling_compress_plan.dart
features/deepceiling/data/deepceiling_draft_store.dart
features/deepceiling/data/deepceiling_errors.dart
features/deepceiling/data/deepceiling_firebase_identity.dart
features/deepceiling/data/deepceiling_http_log.dart
features/deepceiling/data/deepceiling_image_codec.dart
features/deepceiling/data/deepceiling_module.dart
features/deepceiling/data/deepceiling_session_cleaner.dart
features/deepceiling/data/deepceiling_session_rules.dart
features/deepceiling/data/deepceiling_session_storage.dart
features/deepceiling/data/models/deepceiling_models.dart
features/deepceiling/data/repositories/deepceiling_auth_repository.dart
features/deepceiling/data/repositories/deepceiling_detect_repository.dart
features/deepceiling/data/sheet_scan_photo_cache.dart
features/deepceiling/domain/angle_classifier.dart
features/deepceiling/domain/bbox_padding.dart
features/deepceiling/domain/bbox_reading_order.dart
features/deepceiling/domain/fast_path_merge.dart
features/deepceiling/domain/ocr_contour.dart
features/deepceiling/domain/sheet_ceiling.dart
features/deepceiling/domain/size_units.dart
features/deepceiling/mapping/deepceiling_drawing_importer.dart
features/deepceiling/mapping/sheet_scan_order_importer.dart
features/deepceiling/presentation/sheet_scan_account_card.dart
features/deepceiling/presentation/sheet_scan_auth_sheet.dart
features/deepceiling/presentation/sheet_scan_camera.dart
features/deepceiling/presentation/sheet_scan_chrome.dart
features/deepceiling/presentation/sheet_scan_intro.dart
features/deepceiling/presentation/sheet_scan_length_panel.dart
features/deepceiling/presentation/sheet_scan_navigation.dart
features/deepceiling/presentation/sheet_scan_painters.dart
features/deepceiling/presentation/sheet_scan_screen.dart
features/deepceiling/presentation/sheet_scan_steps.dart
features/deepceiling/presentation/sheet_scan_viewport.dart
```

### features/directory_pricing

```
features/directory_pricing/global_pricing_batch_screen.dart
features/directory_pricing/pricing_wizard_widgets.dart
```

### features/directory_settings

```
features/directory_settings/directory_data_settings_screen.dart
features/directory_settings/directory_data_settings_widgets.dart
```

### features/document_hub

```
features/document_hub/cubit/document_hub_cubit.dart
features/document_hub/cubit/document_hub_state.dart
features/document_hub/document_hub_actions_dialog.dart
features/document_hub/document_hub_ephemeral_editor_route_args.dart
features/document_hub/document_hub_ephemeral_editor_screen.dart
features/document_hub/document_hub_opener.dart
features/document_hub/document_hub_route_args.dart
features/document_hub/document_hub_screen.dart
features/document_hub/models/document_hub_context.dart
features/document_hub/models/document_hub_template_ref.dart
features/document_hub/widgets/document_hub_action_card.dart
features/document_hub/widgets/document_hub_templates_sheet.dart
```

### features/document_templates

```
features/document_templates/cubit/document_templates_cubit.dart
features/document_templates/cubit/document_templates_state.dart
features/document_templates/document_template_editor_route_args.dart
features/document_templates/document_template_editor_screen.dart
features/document_templates/document_template_placeholders.dart
features/document_templates/document_template_requisites_insert.dart
features/document_templates/document_templates_screen.dart
features/document_templates/editor/document_editor_route_transition.dart
features/document_templates/editor/document_editor_toolbar.dart
features/document_templates/editor/document_format_appearance.dart
features/document_templates/editor/document_quill_theme.dart
features/document_templates/editor/document_spreadsheet_editor.dart
features/document_templates/editor/document_word_editor.dart
features/document_templates/editor/spreadsheet_edit_commit.dart
features/document_templates/editor/spreadsheet_format_actions.dart
features/document_templates/editor/spreadsheet_format_toolbar.dart
features/document_templates/editor/spreadsheet_grid_viewport.dart
features/document_templates/editor/spreadsheet_rich_text_invalidation.dart
features/document_templates/editor/spreadsheet_worksheet_theme.dart
features/document_templates/widgets/document_template_list_card.dart
features/document_templates/widgets/document_template_loading_overlay.dart
features/document_templates/widgets/document_template_placeholder_picker.dart
features/document_templates/widgets/document_templates_expandable_fab.dart
features/document_templates/widgets/document_templates_help_dialog.dart
features/document_templates/xlsx/xlsx_structure_state.dart
```

### features/error

```
features/error/initialization_error_screen.dart
```

### features/home

```
features/home/home_navigation.dart
features/home/home_shell_header.dart
features/home/home_shell_scope.dart
features/home/home_shell_screen.dart
features/home/home_shell_scroll_opacity.dart
features/home/invitation_count_badge.dart
features/home/side_menu.dart
```

### features/invitations

```
features/invitations/invitations_screen.dart
```

### features/magic_eraser

```
features/magic_eraser/data/migan_inpaint_service.dart
features/magic_eraser/data/migan_model_store.dart
features/magic_eraser/data/migan_native_crash_guard.dart
features/magic_eraser/data/migan_working_image.dart
features/magic_eraser/presentation/magic_eraser_navigation.dart
features/magic_eraser/presentation/magic_eraser_save_result.dart
features/magic_eraser/presentation/magic_eraser_screen.dart
features/magic_eraser/presentation/widgets/magic_eraser_brush_canvas.dart
features/magic_eraser/presentation/widgets/magic_eraser_controls.dart
features/magic_eraser/presentation/widgets/magic_eraser_free_viewport.dart
features/magic_eraser/presentation/widgets/magic_eraser_save_choice_sheet.dart
```

### features/new_drawing

```
features/new_drawing/blocs/ceiling_print_form/ceiling_print_form_cubit.dart
features/new_drawing/blocs/drawing_bloc.dart
features/new_drawing/blocs/drawing_event.dart
features/new_drawing/blocs/drawing_state.dart
features/new_drawing/blocs/estimate_bloc.dart
features/new_drawing/blocs/estimate_event.dart
features/new_drawing/blocs/estimate_pdf/estimate_pdf_cubit.dart
features/new_drawing/blocs/estimate_pdf/order_estimate_pdf_cubit.dart
features/new_drawing/blocs/estimate_pdf/order_estimate_pdf_state.dart
features/new_drawing/blocs/estimate_state.dart
features/new_drawing/blocs/laser_ruler_bloc.dart
features/new_drawing/blocs/live_view_transform.dart
features/new_drawing/data/ceiling_print_form_composer.dart
features/new_drawing/data/estimate_order_pdf_composer.dart
features/new_drawing/data/estimate_pdf_extras_composer.dart
features/new_drawing/models/additional_form.dart
features/new_drawing/models/additional_form_catalog.dart
features/new_drawing/models/ceiling_print_form/ceiling_print_form_data.dart
features/new_drawing/models/ceiling_print_form/ceiling_print_form_labels.dart
features/new_drawing/models/ceiling_print_form/ceiling_print_form_settings.dart
features/new_drawing/models/ceiling_print_form/ceiling_print_form_template.dart
features/new_drawing/models/drawing_data.dart
features/new_drawing/models/drawing_enums.dart
features/new_drawing/models/drawing_fixture.dart
features/new_drawing/models/drawing_fixture_style.dart
features/new_drawing/models/drawing_fixture_type.dart
features/new_drawing/models/drawing_hint_badge.dart
features/new_drawing/models/drawing_hint_photo.dart
features/new_drawing/models/drawing_layer_interaction.dart
features/new_drawing/models/drawing_layer_visibility.dart
features/new_drawing/models/drawing_line.dart
features/new_drawing/models/drawing_point.dart
features/new_drawing/models/drawing_polygon.dart
features/new_drawing/models/estimate_pdf/estimate_order_pdf_data.dart
features/new_drawing/models/estimate_pdf/estimate_pdf_data.dart
features/new_drawing/models/estimate_pdf/estimate_pdf_labels.dart
features/new_drawing/models/estimate_pdf/estimate_pdf_settings.dart
features/new_drawing/models/estimate_pdf/estimate_pdf_template.dart
features/new_drawing/models/estimate_pdf/order_pdf_order_settings.dart
features/new_drawing/models/fixture_bound_product.dart
features/new_drawing/models/fixture_dimension_edit_request.dart
features/new_drawing/models/fixture_dimension_kind.dart
features/new_drawing/models/fixture_gesture_sessions.dart
features/new_drawing/models/float_point.dart
features/new_drawing/models/hint_badge_gesture_sessions.dart
features/new_drawing/models/hint_badge_resize.dart
features/new_drawing/models/seam_settings.dart
features/new_drawing/room3d/room_build.dart
features/new_drawing/room3d/room_finish.dart
features/new_drawing/room3d/room_plan.dart
features/new_drawing/room3d/room_preview_notice.dart
features/new_drawing/room3d/room_preview_screen.dart
features/new_drawing/services/additional_form_service.dart
features/new_drawing/services/algo_build_service.dart
features/new_drawing/services/ceiling_print_form/ceiling_drawing_png_resolver.dart
features/new_drawing/services/ceiling_print_form/ceiling_print_form_drawing_capture.dart
features/new_drawing/services/ceiling_print_form/ceiling_print_form_pdf_service.dart
features/new_drawing/services/ceiling_print_form/ceiling_print_form_templates_store.dart
features/new_drawing/services/drawing_coordinate_service.dart
features/new_drawing/services/drawing_layout_lerp.dart
features/new_drawing/services/drawing_overlay_compact.dart
features/new_drawing/services/estimate_pdf/estimate_pdf_image_loader.dart
features/new_drawing/services/estimate_pdf/estimate_pdf_service.dart
features/new_drawing/services/estimate_pdf/estimate_pdf_templates_store.dart
features/new_drawing/services/estimate_stream_merge.dart
features/new_drawing/services/fixture_bound_quantity_resolver.dart
features/new_drawing/services/fixture_dimension_service.dart
features/new_drawing/services/fixture_estimate_reconciler.dart
features/new_drawing/services/fixture_host_edge_map.dart
features/new_drawing/services/fixture_host_rebind_service.dart
features/new_drawing/services/fixture_placement_service.dart
features/new_drawing/services/fixture_product_templates_service.dart
features/new_drawing/services/fixture_trim_layout_service.dart
features/new_drawing/services/geometry_service.dart
features/new_drawing/services/hint_badge_image_cache.dart
features/new_drawing/services/hint_badge_layout_service.dart
features/new_drawing/services/hint_badge_photo_grid.dart
features/new_drawing/services/hint_badge_photo_service.dart
features/new_drawing/services/math_utils.dart
features/new_drawing/services/pdf/pdf_ceiling_media_row.dart
features/new_drawing/services/pdf/pdf_document_theme.dart
features/new_drawing/services/pdf/pdf_media_aspect_grid.dart
features/new_drawing/services/pdf/pdf_media_aspect_packer.dart
features/new_drawing/services/pdf/pdf_page_break_rules.dart
features/new_drawing/services/pdf/pdf_styled_media_section.dart
features/new_drawing/services/polygon_build_service.dart
features/new_drawing/services/seam_service.dart
features/new_drawing/services/track_light_layout_service.dart
features/new_drawing/ui/additional_forms_history_screen.dart
features/new_drawing/ui/ceiling_build_screen.dart
features/new_drawing/ui/ceiling_print_form/ceiling_print_form_opener.dart
features/new_drawing/ui/ceiling_print_form/ceiling_print_form_screen.dart
features/new_drawing/ui/ceiling_print_form/print_form_filename.dart
features/new_drawing/ui/ceiling_print_form/widgets/print_form_media_picker_section.dart
features/new_drawing/ui/ceiling_print_form/widgets/print_form_preview_tab.dart
features/new_drawing/ui/ceiling_print_form/widgets/print_form_settings_bool_toggle.dart
features/new_drawing/ui/ceiling_print_form/widgets/print_form_settings_tab.dart
features/new_drawing/ui/ceiling_print_form/widgets/print_form_template_selector.dart
features/new_drawing/ui/ceiling_select_screen.dart
features/new_drawing/ui/estimate_pdf/estimate_pdf_screen.dart
features/new_drawing/ui/estimate_pdf/order_estimate_pdf_screen.dart
features/new_drawing/ui/estimate_pdf/widgets/estimate_pdf_media_picker_section.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_ceiling_footer_note_field.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_ceilings_section.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_footer_note_field.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_order_settings_bool_toggle.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_order_totals_section.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_preview_tab.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_settings_bool_toggle.dart
features/new_drawing/ui/estimate_pdf/widgets/order_pdf_settings_tab.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_ceiling_settings_panel.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_excluded_products_section.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_preview_tab.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_section_card.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_settings_bool_toggle.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_settings_footer_note_field.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_settings_section_header.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_settings_tab.dart
features/new_drawing/ui/estimate_pdf/widgets/pdf_template_selector.dart
features/new_drawing/ui/styles/dashed_path_helper.dart
features/new_drawing/ui/styles/drawing_layer_dimming.dart
features/new_drawing/ui/styles/drawing_paint_styles.dart
features/new_drawing/ui/styles/drawing_renderer.dart
features/new_drawing/ui/styles/drawing_text_styles.dart
features/new_drawing/ui/styles/fixture_canvas_icons.dart
features/new_drawing/ui/widgets/additional_forms_bottom_panel.dart
features/new_drawing/ui/widgets/ai_recognize_shimmer.dart
features/new_drawing/ui/widgets/build_assistant_panel.dart
features/new_drawing/ui/widgets/ceiling_app_bar.dart
features/new_drawing/ui/widgets/ceiling_nav_bar.dart
features/new_drawing/ui/widgets/common/ceiling_texture_photo_carousel.dart
features/new_drawing/ui/widgets/common/ceiling_texture_preview.dart
features/new_drawing/ui/widgets/common/drawing_carousel_slider_sync.dart
features/new_drawing/ui/widgets/common/enter_panel_value_field.dart
features/new_drawing/ui/widgets/common/estimate_product_sheet_header.dart
features/new_drawing/ui/widgets/common/estimate_quantity_hint.dart
features/new_drawing/ui/widgets/common/fixture_action_sheet_chrome.dart
features/new_drawing/ui/widgets/common/fixture_color_picker_row.dart
features/new_drawing/ui/widgets/common/fixture_custom_color_sheet.dart
features/new_drawing/ui/widgets/common/fixture_estimate_multiplicity_hint.dart
features/new_drawing/ui/widgets/common/fixture_type_canvas_badge.dart
features/new_drawing/ui/widgets/common/laser_measurement_listener.dart
features/new_drawing/ui/widgets/common/virtual_keyboard.dart
features/new_drawing/ui/widgets/drawing_canvas.dart
features/new_drawing/ui/widgets/drawing_fixture_catalog_panel.dart
features/new_drawing/ui/widgets/drawing_fixture_edit_panel.dart
features/new_drawing/ui/widgets/drawing_fixture_l10n.dart
features/new_drawing/ui/widgets/drawing_fixture_placement_bar.dart
features/new_drawing/ui/widgets/drawing_fixture_toolbar_button.dart
features/new_drawing/ui/widgets/drawing_gesture_layer.dart
features/new_drawing/ui/widgets/drawing_layer_visibility_panel.dart
features/new_drawing/ui/widgets/drawing_layer_visibility_toolbar.dart
features/new_drawing/ui/widgets/drawing_magnifier.dart
features/new_drawing/ui/widgets/drawing_panel_area.dart
features/new_drawing/ui/widgets/drawing_route_overlay.dart
features/new_drawing/ui/widgets/drawing_toolbar.dart
features/new_drawing/ui/widgets/drawing_workspace.dart
features/new_drawing/ui/widgets/enter_angles_panel.dart
features/new_drawing/ui/widgets/enter_diagonals_panel.dart
features/new_drawing/ui/widgets/enter_sides_and_angles_panel.dart
features/new_drawing/ui/widgets/enter_sides_and_diagonals_panel.dart
features/new_drawing/ui/widgets/enter_sides_panel.dart
features/new_drawing/ui/widgets/estimate_edit_sheets.dart
features/new_drawing/ui/widgets/estimate_tab.dart
features/new_drawing/ui/widgets/fixture_bind_quantity_sheet.dart
features/new_drawing/ui/widgets/fixture_delete_scope_dialog.dart
features/new_drawing/ui/widgets/fixture_dimension_input_sheet.dart
features/new_drawing/ui/widgets/fixture_properties_sheet.dart
features/new_drawing/ui/widgets/fixture_rename_dialog.dart
features/new_drawing/ui/widgets/fixture_sibling_bindings_offer_sheet.dart
features/new_drawing/ui/widgets/fixture_trim_cut_kind_sheet.dart
features/new_drawing/ui/widgets/fixture_trim_insert_sheet.dart
features/new_drawing/ui/widgets/fixture_unbind_scope_dialog.dart
features/new_drawing/ui/widgets/fixture_wall_placement_scope_sheet.dart
features/new_drawing/ui/widgets/hint_badge_edit_panel.dart
features/new_drawing/ui/widgets/hint_badge_form_dialog.dart
features/new_drawing/ui/widgets/laser_device_select_sheet.dart
features/new_drawing/ui/widgets/seam_bottom_panel.dart
features/new_drawing/ui/widgets/step_by_step_panel.dart
features/new_drawing/ui/widgets/texture_edit_sheet.dart
```

### features/notifications

```
features/notifications/notification_open_screen.dart
features/notifications/notifications_history_screen.dart
features/notifications/production_status_notification_setting.dart
```

### features/onboarding

```
features/onboarding/onboarding_screen_new.dart
features/onboarding/widgets/legal_agreements_dialog.dart
```

### features/orders

```
features/orders/ceiling_product_search_screen.dart
features/orders/order_calendar_screen.dart
features/orders/order_client_extra_info_screen.dart
features/orders/order_copy_flow.dart
features/orders/order_detail_screen.dart
features/orders/order_event_reminders_screen.dart
features/orders/order_search_screen.dart
features/orders/order_search_settings_screen.dart
features/orders/order_status_picker_screen.dart
features/orders/orders_archive_screen.dart
features/orders/orders_screen.dart
features/orders/payment_receipt_preview_screen.dart
features/orders/reminders_settings_screen.dart
features/orders/services/payment_receipt_pdf_service.dart
features/orders/widgets/ceiling_name_templates_screen.dart
features/orders/widgets/ceiling_photo_gallery_section.dart
features/orders/widgets/lead_source_templates_screen.dart
features/orders/widgets/order_actions_dialog.dart
features/orders/widgets/order_chats_tasks_page.dart
features/orders/widgets/order_custom_reminder_sheet.dart
features/orders/widgets/order_detail_navigation_bar.dart
features/orders/widgets/order_estimate_ceiling_tile.dart
features/orders/widgets/order_estimate_finance_dashboard.dart
features/orders/widgets/order_estimate_page.dart
features/orders/widgets/order_event_reminder_editor.dart
features/orders/widgets/order_field_quick_actions.dart
features/orders/widgets/order_list_card.dart
features/orders/widgets/order_numbering_dialog.dart
features/orders/widgets/order_numbering_hint_section.dart
features/orders/widgets/order_payment_item_editor.dart
features/orders/widgets/order_payment_ledger_section.dart
features/orders/widgets/order_schedule_calendar.dart
features/orders/widgets/order_schedule_date_picker.dart
features/orders/widgets/reminder_preferences_editor.dart
features/orders/widgets/reminder_settings_ui.dart
```

### features/product_directory

```
features/product_directory/bundle_product_search_screen.dart
features/product_directory/dialogs/category_dialog.dart
features/product_directory/product_detail_screen.dart
features/product_directory/product_manufacturers_screen.dart
features/product_directory/product_search_screen_new.dart
features/product_directory/universal_products_screen.dart
features/product_directory/widgets/product_category_list_card.dart
features/product_directory/widgets/product_copy_to_company_dialog.dart
features/product_directory/widgets/product_directory_product_card.dart
features/product_directory/widgets/product_type_badge.dart
```

### features/production

```
features/production/production_action_grid.dart
features/production/production_link_flow.dart
features/production/production_link_network.dart
features/production/production_manufacturer_card.dart
features/production/production_manufacturer_identity.dart
features/production/production_manufacturer_info_screen.dart
features/production/production_manufacturer_mark.dart
features/production/production_manufacturer_rows.dart
features/production/production_owner_qr_screen.dart
features/production/production_owner_qr_share.dart
features/production/production_qr_photo.dart
features/production/production_qr_photo_prepare.dart
features/production/send_to_production_screen.dart
```

### features/profile

```
features/profile/edit_profile_screen.dart
features/profile/profile_screen.dart
```

### features/requisites

```
features/requisites/requisites_screen.dart
```

### features/settings

```
features/settings/language_selection_screen.dart
features/settings/settings_screen.dart
```

### features/shared

```
features/shared/ceiling_trash_style_card.dart
features/shared/drawing_preview.dart
```

### features/splash

```
features/splash/splash_screen_new.dart
```

### features/support

```
features/support/support_messenger.dart
features/support/support_screen.dart
```

### features/tasks

```
features/tasks/task_editor_screen.dart
features/tasks/task_notifications_screen.dart
features/tasks/task_order_picker_screen.dart
features/tasks/tasks_screens.dart
features/tasks/widgets/task_assignee_sheets.dart
features/tasks/widgets/task_reminder_settings.dart
```

### features/texture_directory

```
features/texture_directory/ceiling_texture_search_screen.dart
features/texture_directory/manufacturers_screen.dart
features/texture_directory/texture_bind_to_ceiling_screen.dart
features/texture_directory/texture_catalogs_screen.dart
features/texture_directory/texture_color_detail_screen.dart
features/texture_directory/texture_detail_screen.dart
features/texture_directory/texture_directory_max_width.dart
features/texture_directory/texture_search_screen_new.dart
features/texture_directory/texture_size_range_sheet.dart
features/texture_directory/textures_screen.dart
features/texture_directory/widgets/texture_catalog_list_card.dart
features/texture_directory/widgets/texture_copy_to_company_dialog.dart
features/texture_directory/widgets/texture_directory_cards.dart
features/texture_directory/widgets/texture_item_type_badge.dart
```

### features/trash

```
features/trash/trash_screen.dart
```

### features/update

```
features/update/update_required_screen.dart
```

### utils

```
utils/country_currency_utils.dart
utils/currency_utils.dart
utils/email_format_utils.dart
utils/firebase_error_translator.dart
utils/localization/app_language_catalog.dart
utils/localization/email_flow_status_text.dart
utils/localization/locale.dart
utils/localization/locale_format.dart
utils/localization/retry_status_text.dart
utils/logging/app_boot_trace.dart
utils/logging/auth_id_token_trace.dart
utils/number_format_utils.dart
utils/phone_format_utils.dart
utils/preferences/preferences_manager.dart
```
