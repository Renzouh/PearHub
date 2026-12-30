mod accounts;
mod bootstrap;
mod config;
mod instance;
mod launcher;

type Result<T> = std::result::Result<T, String>;

pub fn run() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            config::load_config, config::save_config, config::open_folder,
            accounts::list_accounts, accounts::add_offline_account,
            accounts::remove_account, accounts::select_account,
            accounts::start_microsoft_auth, accounts::cancel_microsoft_auth,
            accounts::refresh_microsoft_account, accounts::open_external_url,
            accounts::get_microsoft_auth_config, accounts::open_microsoft_config,
            instance::check_instance_files, instance::import_optifine_jar,
            bootstrap::prepare_instance, launcher::launch_game
        ])
        .run(tauri::generate_context!())
        .expect("PearHub startup failed");
}
