use std::fs;
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::Duration;

use keyring::Entry;
use md5::{Digest, Md5};
use reqwest::Client;
use serde::Deserialize;
use serde_json::{json, Value};
use tauri::{AppHandle, Emitter};
use uuid::Uuid;

use crate::models::{AccountStored, AccountType, DeviceCodeSession, StoredSecrets};

const CLIENT_IDS: [&str; 3] = [
    "c36a9fb6-4f2a-41ff-90bd-ae7cc92031eb",
    "54fd49e4-2103-4044-9603-2b028c814ec3",
    "00000000402b5328",
];

const KEYRING_SERVICE: &str = "net.starclient.launcher";
const DEVICE_CODE_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
const TOKEN_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
const XBL_AUTH_URL: &str = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_AUTH_URL: &str = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN_URL: &str = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_PROFILE_URL: &str = "https://api.minecraftservices.com/minecraft/profile";

#[derive(Deserialize)]
struct DeviceCodeResponse {
    device_code: Option<String>,
    user_code: Option<String>,
    verification_uri: Option<String>,
    expires_in: Option<u64>,
    interval: Option<u64>,
    error_description: Option<String>,
}

const CREDENTIAL_CHUNK_CHARS: usize = 900;

fn chunk_meta_key(uuid: &str) -> String {
    format!("{uuid}:chunks")
}

fn chunk_key(uuid: &str, idx: usize) -> String {
    format!("{uuid}:chunk:{idx}")
}

pub fn save_account_secrets(uuid: &str, secrets: &StoredSecrets) -> Result<(), String> {
    let payload = serde_json::to_string(secrets)
        .map_err(|e| format!("Failed serializing account tokens: {e}"))?;

    let prev_count: usize = Entry::new(KEYRING_SERVICE, &chunk_meta_key(uuid))
        .ok()
        .and_then(|e| e.get_password().ok())
        .and_then(|s| s.trim().parse::<usize>().ok())
        .unwrap_or(0);

    let chars: Vec<char> = payload.chars().collect();
    let chunks: Vec<String> = if chars.is_empty() {
        vec![String::new()]
    } else {
        chars
            .chunks(CREDENTIAL_CHUNK_CHARS)
            .map(|c| c.iter().collect())
            .collect()
    };

    for (idx, chunk) in chunks.iter().enumerate() {
        let entry = Entry::new(KEYRING_SERVICE, &chunk_key(uuid, idx))
            .map_err(|e| format!("Failed opening Windows Credential Manager entry: {e}"))?;
        entry
            .set_password(chunk)
            .map_err(|e| format!("Failed storing encrypted credentials: {e}"))?;
    }

    let meta_entry = Entry::new(KEYRING_SERVICE, &chunk_meta_key(uuid))
        .map_err(|e| format!("Failed opening Windows Credential Manager metadata entry: {e}"))?;
    meta_entry
        .set_password(&chunks.len().to_string())
        .map_err(|e| format!("Failed storing credential chunk count: {e}"))?;

    for idx in chunks.len()..prev_count {
        if let Ok(stale) = Entry::new(KEYRING_SERVICE, &chunk_key(uuid, idx)) {
            let _ = stale.delete_credential();
        }
    }
    if let Ok(legacy) = Entry::new(KEYRING_SERVICE, uuid) {
        let _ = legacy.delete_credential();
    }

    Ok(())
}

pub fn load_account_secrets(uuid: &str) -> Result<StoredSecrets, String> {
    let payload = if let Ok(meta_entry) = Entry::new(KEYRING_SERVICE, &chunk_meta_key(uuid)) {
        if let Ok(count_str) = meta_entry.get_password() {
            let count = count_str
                .trim()
                .parse::<usize>()
                .map_err(|_| format!("Invalid credential chunk count for account {uuid}"))?;
            let mut combined = String::new();
            for idx in 0..count {
                let entry = Entry::new(KEYRING_SERVICE, &chunk_key(uuid, idx))
                    .map_err(|e| format!("Failed opening credential chunk {idx}: {e}"))?;
                let part = entry
                    .get_password()
                    .map_err(|e| format!("Missing stored credential chunk {idx} for {uuid}: {e}"))?;
                combined.push_str(&part);
            }
            combined
        } else {
            let legacy = Entry::new(KEYRING_SERVICE, uuid)
                .map_err(|e| format!("Failed opening Windows Credential Manager entry: {e}"))?;
            legacy
                .get_password()
                .map_err(|e| format!("No stored tokens for account {uuid}: {e}"))?
        }
    } else {
        let legacy = Entry::new(KEYRING_SERVICE, uuid)
            .map_err(|e| format!("Failed opening Windows Credential Manager entry: {e}"))?;
        legacy
            .get_password()
            .map_err(|e| format!("No stored tokens for account {uuid}: {e}"))?
    };

    let secrets: StoredSecrets = serde_json::from_str(&payload)
        .map_err(|e| format!("Stored credential payload was invalid: {e}"))?;
    Ok(secrets)
}

pub fn delete_account_secrets(uuid: &str) {
    if let Ok(meta_entry) = Entry::new(KEYRING_SERVICE, &chunk_meta_key(uuid)) {
        if let Ok(count_str) = meta_entry.get_password() {
            if let Ok(count) = count_str.trim().parse::<usize>() {
                for idx in 0..count {
                    if let Ok(entry) = Entry::new(KEYRING_SERVICE, &chunk_key(uuid, idx)) {
                        let _ = entry.delete_credential();
                    }
                }
            }
        }
        let _ = meta_entry.delete_credential();
    }
    if let Ok(legacy) = Entry::new(KEYRING_SERVICE, uuid) {
        let _ = legacy.delete_credential();
    }
}

pub fn create_offline_account(username: &str) -> Result<AccountStored, String> {
    let clean = username.trim();
    if clean.is_empty() {
        return Err("Username cannot be empty".to_string());
    }
    let clean: String = clean.chars().take(16).collect();
    let input = format!("OfflinePlayer:{clean}");
    let mut hash = Md5::digest(input.as_bytes());
    hash[6] = (hash[6] & 0x0f) | 0x30;
    hash[8] = (hash[8] & 0x3f) | 0x80;
    let uuid = Uuid::from_bytes(hash.into()).to_string();

    Ok(AccountStored {
        id: uuid.clone(),
        account_type: AccountType::Offline,
        username: clean,
        uuid,
        has_refresh_token: false,
    })
}

pub async fn request_device_code(client: &Client) -> Result<DeviceCodeSession, String> {
    let mut last_err = "Failed to request Microsoft device code".to_string();

    for cid in CLIENT_IDS {
        let resp = client
            .post(DEVICE_CODE_URL)
            .header("Accept", "application/json")
            .form(&[
                ("client_id", cid),
                ("scope", "XboxLive.signin offline_access"),
            ])
            .send()
            .await;

        match resp {
            Ok(r) => {
                let status = r.status();
                let parsed = r.json::<DeviceCodeResponse>().await;
                if let Ok(body) = parsed {
                    if status.is_success() {
                        if let (Some(dc), Some(uc)) = (body.device_code, body.user_code) {
                            return Ok(DeviceCodeSession {
                                client_id: cid.to_string(),
                                device_code: dc,
                                user_code: uc,
                                verification_uri: body
                                    .verification_uri
                                    .unwrap_or_else(|| "https://www.microsoft.com/link".to_string()),
                                expires_in: body.expires_in.unwrap_or(900),
                                interval_seconds: body.interval.unwrap_or(5).max(3),
                            });
                        }
                    }
                    if let Some(desc) = body.error_description {
                        last_err = format!("Device code error ({status}): {desc}");
                    }
                }
            }
            Err(e) => {
                last_err = format!("Network error requesting device code: {e}");
            }
        }
    }

    Err(last_err)
}

pub async fn poll_and_complete_login(
    client: &Client,
    session: &DeviceCodeSession,
    cancelled: Arc<AtomicBool>,
    app: &AppHandle,
) -> Result<(AccountStored, StoredSecrets), String> {
    let deadline = tokio::time::Instant::now() + Duration::from_secs(session.expires_in);
    let mut sleep_secs = session.interval_seconds.max(3);

    while tokio::time::Instant::now() < deadline {
        if cancelled.load(Ordering::Relaxed) {
            return Err("Login cancelled.".to_string());
        }
        tokio::time::sleep(Duration::from_secs(sleep_secs)).await;
        if cancelled.load(Ordering::Relaxed) {
            return Err("Login cancelled.".to_string());
        }

        let resp = client
            .post(TOKEN_URL)
            .header("Accept", "application/json")
            .form(&[
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("client_id", session.client_id.as_str()),
                ("device_code", session.device_code.as_str()),
            ])
            .send()
            .await
            .map_err(|e| format!("Token poll failed: {e}"))?;

        let status = resp.status();
        let json: Value = resp
            .json()
            .await
            .map_err(|e| format!("Invalid Microsoft token response: {e}"))?;

        if status.is_success() {
            if let Some(ms_access) = json.get("access_token").and_then(|v| v.as_str()) {
                let ms_refresh = json
                    .get("refresh_token")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .to_string();
                return complete_xbox_and_mc_chain(
                    client,
                    ms_access,
                    &ms_refresh,
                    &session.client_id,
                    Some(app),
                )
                .await;
            }
        }

        let err_code = json.get("error").and_then(|v| v.as_str()).unwrap_or("");
        match err_code {
            "authorization_pending" => {}
            "slow_down" => sleep_secs += 2,
            "expired_token" => {
                return Err("Device code expired. Please try again.".to_string());
            }
            _ => {
                let desc = json
                    .get("error_description")
                    .and_then(|v| v.as_str())
                    .unwrap_or(err_code);
                return Err(format!("Microsoft login error: {desc}"));
            }
        }
    }

    Err("Microsoft login timed out.".to_string())
}

pub async fn refresh_microsoft_account(
    client: &Client,
    account: &AccountStored,
) -> Result<(AccountStored, StoredSecrets), String> {
    let secrets = load_account_secrets(&account.uuid)?;
    if secrets.refresh_token.trim().is_empty() {
        return Err("Account does not have a refresh token; please sign in again.".to_string());
    }
    let cid = if secrets.client_id.trim().is_empty() {
        CLIENT_IDS[0].to_string()
    } else {
        secrets.client_id.clone()
    };

    let resp = client
        .post(TOKEN_URL)
        .header("Accept", "application/json")
        .form(&[
            ("client_id", cid.as_str()),
            ("refresh_token", secrets.refresh_token.as_str()),
            ("grant_type", "refresh_token"),
            ("scope", "XboxLive.signin offline_access"),
        ])
        .send()
        .await
        .map_err(|e| format!("Failed refreshing Microsoft token: {e}"))?;

    let status = resp.status();
    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Invalid refresh token JSON: {e}"))?;

    if !status.is_success() {
        return Err(format!("Microsoft token refresh failed (HTTP {status})"));
    }

    let ms_access = json
        .get("access_token")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing access_token in refresh response".to_string())?;
    let new_refresh = json
        .get("refresh_token")
        .and_then(|v| v.as_str())
        .unwrap_or(&secrets.refresh_token)
        .to_string();

    complete_xbox_and_mc_chain(client, ms_access, &new_refresh, &cid, None).await
}

async fn complete_xbox_and_mc_chain(
    client: &Client,
    ms_access_token: &str,
    ms_refresh_token: &str,
    client_id: &str,
    app: Option<&AppHandle>,
) -> Result<(AccountStored, StoredSecrets), String> {
    if let Some(a) = app {
        let _ = a.emit("auth-status", "Authenticating with Xbox Live...");
    }
    let (xbl_token, uhs) = authenticate_xbl(client, ms_access_token).await?;

    if let Some(a) = app {
        let _ = a.emit("auth-status", "Authorizing XSTS token...");
    }
    let (xsts_token, _) = authorize_xsts(client, &xbl_token).await?;

    if let Some(a) = app {
        let _ = a.emit("auth-status", "Logging into Minecraft Services...");
    }
    let mc_token = login_with_xbox(client, &uhs, &xsts_token).await?;

    if let Some(a) = app {
        let _ = a.emit("auth-status", "Fetching Minecraft profile...");
    }
    let (uuid, username) = fetch_mc_profile(client, &mc_token).await?;

    let secrets = StoredSecrets {
        access_token: mc_token,
        refresh_token: ms_refresh_token.to_string(),
        client_id: client_id.to_string(),
    };
    save_account_secrets(&uuid, &secrets)?;

    let stored = AccountStored {
        id: uuid.clone(),
        account_type: AccountType::Microsoft,
        username,
        uuid,
        has_refresh_token: !ms_refresh_token.is_empty(),
    };

    Ok((stored, secrets))
}

async fn authenticate_xbl(client: &Client, ms_access: &str) -> Result<(String, String), String> {
    let candidates = [
        format!("d={ms_access}"),
        format!("t={ms_access}"),
        ms_access.to_string(),
    ];

    let mut last_status = reqwest::StatusCode::BAD_REQUEST;
    let mut last_body = String::new();
    let mut ok_resp = None;

    for ticket in &candidates {
        let resp = send_xbl(client, ticket).await?;
        if resp.status().is_success() {
            ok_resp = Some(resp);
            break;
        }
        last_status = resp.status();
        last_body = resp.text().await.unwrap_or_default();
    }

    let Some(resp) = ok_resp else {
        let detail = if last_body.trim().is_empty() {
            String::new()
        } else {
            format!(" - {}", last_body.trim())
        };
        return Err(format!("Xbox Live authentication failed (HTTP {last_status}{detail})"));
    };

    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Failed parsing XBL response: {e}"))?;
    let token = json
        .get("Token")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing Token in XBL response".to_string())?
        .to_string();
    let uhs = json
        .get("DisplayClaims")
        .and_then(|d| d.get("xui"))
        .and_then(|x| x.get(0))
        .and_then(|u| u.get("uhs"))
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing uhs in XBL response".to_string())?
        .to_string();
    Ok((token, uhs))
}

async fn send_xbl(client: &Client, ticket: &str) -> Result<reqwest::Response, String> {
    let payload = json!({
        "Properties": {
            "AuthMethod": "RPS",
            "SiteName": "user.auth.xboxlive.com",
            "RpsTicket": ticket
        },
        "RelyingParty": "http://auth.xboxlive.com",
        "TokenType": "JWT"
    });
    client
        .post(XBL_AUTH_URL)
        .header("Accept", "application/json")
        .header("x-xbl-contract-version", "1")
        .json(&payload)
        .send()
        .await
        .map_err(|e| format!("XBL request error: {e}"))
}

async fn authorize_xsts(client: &Client, xbl_token: &str) -> Result<(String, String), String> {
    let payload = json!({
        "Properties": {
            "SandboxId": "RETAIL",
            "UserTokens": [xbl_token]
        },
        "RelyingParty": "rp://api.minecraftservices.com/",
        "TokenType": "JWT"
    });
    let resp = client
        .post(XSTS_AUTH_URL)
        .header("Accept", "application/json")
        .header("x-xbl-contract-version", "1")
        .json(&payload)
        .send()
        .await
        .map_err(|e| format!("XSTS request error: {e}"))?;
    if !resp.status().is_success() {
        let status = resp.status();
        let body = resp.text().await.unwrap_or_default();
        if let Ok(err_json) = serde_json::from_str::<Value>(&body) {
            if let Some(xerr) = err_json.get("XErr").and_then(|v| v.as_u64()) {
                let reason = match xerr {
                    2148916233 => "This Microsoft account does not have an Xbox Live profile yet. Sign in at xbox.com once to create one.",
                    2148916235 => "Xbox Live is not available in your account's country/region.",
                    2148916238 => "Child account cannot sign in without Microsoft Family organizer consent.",
                    _ => "XSTS authorization rejected.",
                };
                return Err(format!("XSTS authorization failed (HTTP {status}, XErr {xerr}): {reason}"));
            }
        }
        return Err(format!("XSTS authorization failed (HTTP {status})"));
    }
    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Failed parsing XSTS response: {e}"))?;
    let token = json
        .get("Token")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing Token in XSTS response".to_string())?
        .to_string();
    let uhs = json
        .get("DisplayClaims")
        .and_then(|d| d.get("xui"))
        .and_then(|x| x.get(0))
        .and_then(|u| u.get("uhs"))
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing uhs in XSTS response".to_string())?
        .to_string();
    Ok((token, uhs))
}

async fn login_with_xbox(client: &Client, uhs: &str, xsts: &str) -> Result<String, String> {
    let payload = json!({
        "identityToken": format!("XBL3.0 x={uhs};{xsts}")
    });
    let resp = client
        .post(MC_LOGIN_URL)
        .header("Accept", "application/json")
        .json(&payload)
        .send()
        .await
        .map_err(|e| format!("Minecraft login request error: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!("Minecraft Xbox login failed (HTTP {})", resp.status()));
    }
    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Failed parsing MC login response: {e}"))?;
    json.get("access_token")
        .and_then(|v| v.as_str())
        .map(str::to_string)
        .ok_or_else(|| "No Minecraft access_token returned".to_string())
}

async fn fetch_mc_profile(client: &Client, mc_token: &str) -> Result<(String, String), String> {
    let resp = client
        .get(MC_PROFILE_URL)
        .bearer_auth(mc_token)
        .header("Accept", "application/json")
        .send()
        .await
        .map_err(|e| format!("Failed fetching Minecraft profile: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!(
            "Account does not own Minecraft Java Edition or token is invalid (HTTP {})",
            resp.status()
        ));
    }
    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Failed parsing MC profile response: {e}"))?;
    let raw_id = json
        .get("id")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing profile id".to_string())?;
    let name = json
        .get("name")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing profile name".to_string())?
        .to_string();

    let clean = raw_id.trim().replace('-', "");
    let uuid = if clean.len() == 32 {
        format!(
            "{}-{}-{}-{}-{}",
            &clean[0..8],
            &clean[8..12],
            &clean[12..16],
            &clean[16..20],
            &clean[20..32]
        )
    } else {
        raw_id.trim().to_string()
    };

    Ok((uuid, name))
}

pub fn sync_accounts_to_profile(profile_dir: &Path, accounts: &[AccountStored]) -> Result<(), String> {
    let cfg_dir = profile_dir.join("config").join("starclient");
    fs::create_dir_all(&cfg_dir)
        .map_err(|e| format!("Failed creating config/starclient dir: {e}"))?;

    let mut arr = Vec::new();
    for acc in accounts {
        let (access_token, refresh_token, client_id) = if acc.account_type == AccountType::Microsoft {
            match load_account_secrets(&acc.uuid) {
                Ok(s) => (s.access_token, s.refresh_token, s.client_id),
                Err(_) => (String::new(), String::new(), String::new()),
            }
        } else {
            (String::new(), String::new(), String::new())
        };

        arr.push(json!({
            "type": match acc.account_type {
                AccountType::Microsoft => "MICROSOFT",
                AccountType::Offline => "OFFLINE",
            },
            "username": acc.username,
            "uuid": acc.uuid,
            "accessToken": access_token,
            "refreshToken": refresh_token,
            "clientId": client_id,
        }));
    }

    let root = json!({ "accounts": arr });
    let raw = serde_json::to_string_pretty(&root)
        .map_err(|e| format!("Failed serializing accounts.json: {e}"))?;
    fs::write(cfg_dir.join("accounts.json"), raw)
        .map_err(|e| format!("Failed writing accounts.json: {e}"))?;
    Ok(())
}
