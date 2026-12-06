use std::collections::HashMap;
use std::fs;
use std::path::Path;

use fastnbt::Value;

use crate::models::SavedServer;

pub fn list_saved_servers(profile_dir: &Path) -> Result<Vec<SavedServer>, String> {
    let path = profile_dir.join("servers.dat");
    if !path.is_file() {
        return Ok(Vec::new());
    }
    let bytes = fs::read(&path).map_err(|e| format!("Failed reading servers.dat: {e}"))?;
    let root: Value =
        fastnbt::from_bytes(&bytes).map_err(|e| format!("Failed parsing servers.dat: {e}"))?;

    let mut out = Vec::new();
    if let Value::Compound(map) = root {
        if let Some(Value::List(list)) = map.get("servers") {
            for entry in list {
                if let Value::Compound(srv) = entry {
                    let ip = match srv.get("ip") {
                        Some(Value::String(s)) => s.clone(),
                        _ => continue,
                    };
                    let name = match srv.get("name") {
                        Some(Value::String(s)) if !s.trim().is_empty() => s.clone(),
                        _ => ip.clone(),
                    };
                    let icon = match srv.get("icon") {
                        Some(Value::String(s)) if !s.is_empty() => Some(s.clone()),
                        _ => None,
                    };
                    out.push(SavedServer { name, ip, icon });
                }
            }
        }
    }
    Ok(out)
}

pub fn add_saved_server(profile_dir: &Path, name: String, ip: String) -> Result<Vec<SavedServer>, String> {
    let clean_ip = ip.trim().to_string();
    if clean_ip.is_empty() {
        return Err("Server address cannot be empty".to_string());
    }
    let clean_name = if name.trim().is_empty() {
        clean_ip.clone()
    } else {
        name.trim().to_string()
    };

    let path = profile_dir.join("servers.dat");
    let mut root_map: HashMap<String, Value> = if path.is_file() {
        let bytes = fs::read(&path).map_err(|e| format!("Failed reading servers.dat: {e}"))?;
        match fastnbt::from_bytes::<Value>(&bytes) {
            Ok(Value::Compound(m)) => m,
            _ => HashMap::new(),
        }
    } else {
        HashMap::new()
    };

    let mut list = match root_map.remove("servers") {
        Some(Value::List(l)) => l,
        _ => Vec::new(),
    };

    let mut srv = HashMap::new();
    srv.insert("name".to_string(), Value::String(clean_name));
    srv.insert("ip".to_string(), Value::String(clean_ip));
    list.push(Value::Compound(srv));

    root_map.insert("servers".to_string(), Value::List(list));
    let nbt_bytes =
        fastnbt::to_bytes(&Value::Compound(root_map)).map_err(|e| format!("NBT encode error: {e}"))?;
    fs::write(&path, nbt_bytes).map_err(|e| format!("Failed writing servers.dat: {e}"))?;
    list_saved_servers(profile_dir)
}

pub fn remove_saved_server(profile_dir: &Path, ip: &str) -> Result<Vec<SavedServer>, String> {
    let path = profile_dir.join("servers.dat");
    if !path.is_file() {
        return Ok(Vec::new());
    }
    let bytes = fs::read(&path).map_err(|e| format!("Failed reading servers.dat: {e}"))?;
    let Value::Compound(mut root_map) =
        fastnbt::from_bytes(&bytes).map_err(|e| format!("Failed parsing servers.dat: {e}"))?
    else {
        return Ok(Vec::new());
    };

    let list = match root_map.remove("servers") {
        Some(Value::List(l)) => l,
        _ => Vec::new(),
    };
    let filtered: Vec<Value> = list
        .into_iter()
        .filter(|entry| match entry {
            Value::Compound(srv) => srv.get("ip").and_then(|v| match v {
                Value::String(s) => Some(s.as_str()),
                _ => None,
            }) != Some(ip),
            _ => true,
        })
        .collect();
    root_map.insert("servers".to_string(), Value::List(filtered));
    let nbt_bytes =
        fastnbt::to_bytes(&Value::Compound(root_map)).map_err(|e| format!("NBT encode error: {e}"))?;
    fs::write(&path, nbt_bytes).map_err(|e| format!("Failed writing servers.dat: {e}"))?;
    list_saved_servers(profile_dir)
}
