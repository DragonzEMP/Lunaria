use serde_json::{json, Value};

fn parse_time(iso: &str) -> i64 {
    chrono::DateTime::parse_from_rfc3339(iso)
        .map(|d| d.timestamp_millis())
        .unwrap_or(0)
}

fn merge_search_history(a: &[Value], b: &[Value]) -> Vec<Value> {
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    for arr in [a, b] {
        for v in arr {
            let Some(s) = v.as_str() else { continue };
            let t = s.trim();
            if t.is_empty() {
                continue;
            }
            let key = t.to_lowercase();
            if seen.contains(&key) {
                continue;
            }
            seen.insert(key);
            out.push(json!(t));
        }
    }
    out.truncate(100);
    out
}

fn merge_saved(a: &[Value], b: &[Value]) -> Vec<Value> {
    let mut order: Vec<String> = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for arr in [a, b] {
        for v in arr {
            let Some(id) = v.get("videoId").and_then(|x| x.as_str()) else { continue };
            if seen.insert(id.to_string()) {
                order.push(id.to_string());
            }
        }
    }
    let mut map = std::collections::HashMap::new();
    for v in a.iter().chain(b.iter()) {
        if let Some(id) = v.get("videoId").and_then(|x| x.as_str()) {
            map.insert(id.to_string(), v.clone());
        }
    }
    order
        .into_iter()
        .filter_map(|id| map.get(&id).cloned())
        .collect()
}

fn playlist_updated_at(v: &Value) -> i64 {
    v.get("updatedAt")
        .and_then(|x| x.as_str())
        .map(parse_time)
        .unwrap_or(0)
}

fn merge_playlists(a: &[Value], b: &[Value]) -> Vec<Value> {
    let mut by_id: std::collections::HashMap<String, Value> = std::collections::HashMap::new();
    for p in a.iter().chain(b.iter()) {
        let Some(id) = p.get("id").and_then(|x| x.as_str()) else { continue };
        let entry = by_id.get(id);
        if entry.is_none() || playlist_updated_at(p) >= playlist_updated_at(entry.unwrap()) {
            by_id.insert(id.to_string(), p.clone());
        }
    }
    let mut vals: Vec<Value> = by_id.into_values().collect();
    vals.sort_by_key(|p| std::cmp::Reverse(playlist_updated_at(p)));
    vals
}

fn played_at(v: &Value) -> i64 {
    v.get("playedAt")
        .and_then(|x| x.as_str())
        .map(parse_time)
        .unwrap_or(0)
}

/// Merge by videoId, keep newest playedAt, sort desc, cap at 20.
fn merge_recent_plays(a: &[Value], b: &[Value]) -> Vec<Value> {
    let mut map: std::collections::HashMap<String, Value> = std::collections::HashMap::new();
    for v in a.iter().chain(b.iter()) {
        let Some(id) = v.get("videoId").and_then(|x| x.as_str()) else { continue };
        let at = played_at(v);
        let prev_at = map.get(id).map(played_at).unwrap_or(-1);
        if at >= prev_at {
            map.insert(id.to_string(), v.clone());
        }
    }
    let mut vals: Vec<Value> = map.into_values().collect();
    vals.sort_by_key(|p| std::cmp::Reverse(played_at(p)));
    vals.truncate(20);
    vals
}

fn merge_roots(a: &[Value], b: &[Value]) -> Vec<Value> {
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    for arr in [a, b] {
        for v in arr {
            let Some(s) = v.as_str() else { continue };
            let t = s.trim();
            if t.is_empty() || !seen.insert(t.to_string()) {
                continue;
            }
            out.push(json!(t));
        }
    }
    out
}

pub fn merge_sync_documents(local: &Value, remote: &Value) -> Value {
    let local_at = local
        .get("updatedAt")
        .and_then(|x| x.as_str())
        .map(parse_time)
        .unwrap_or(0);
    let remote_at = remote
        .get("updatedAt")
        .and_then(|x| x.as_str())
        .map(parse_time)
        .unwrap_or(0);

    let theme = if remote_at > local_at {
        remote.get("theme").cloned()
    } else {
        local.get("theme").cloned()
    }
    .unwrap_or_else(|| json!({}));

    let eq = if remote_at > local_at {
        remote.get("eq").cloned()
    } else {
        local.get("eq").cloned()
    }
    .unwrap_or_else(|| json!({}));

    let (hist_a, hist_b) = if remote_at >= local_at {
        (
            remote.get("online").and_then(|o| o.get("searchHistory")).and_then(|x| x.as_array()),
            local.get("online").and_then(|o| o.get("searchHistory")).and_then(|x| x.as_array()),
        )
    } else {
        (
            local.get("online").and_then(|o| o.get("searchHistory")).and_then(|x| x.as_array()),
            remote.get("online").and_then(|o| o.get("searchHistory")).and_then(|x| x.as_array()),
        )
    };

    let (saved_a, saved_b) = if remote_at >= local_at {
        (
            remote.get("online").and_then(|o| o.get("savedTracks")).and_then(|x| x.as_array()),
            local.get("online").and_then(|o| o.get("savedTracks")).and_then(|x| x.as_array()),
        )
    } else {
        (
            local.get("online").and_then(|o| o.get("savedTracks")).and_then(|x| x.as_array()),
            remote.get("online").and_then(|o| o.get("savedTracks")).and_then(|x| x.as_array()),
        )
    };

    let merged_at = chrono::Utc::now().to_rfc3339_opts(chrono::SecondsFormat::Millis, true);

    let device_id = local
        .get("deviceId")
        .and_then(|x| x.as_str())
        .unwrap_or("desktop");

    json!({
        "syncVersion": 1,
        "updatedAt": merged_at,
        "deviceId": device_id,
        "theme": theme,
        "eq": eq,
        "online": {
            "searchHistory": merge_search_history(
                hist_a.map(|s| s.as_slice()).unwrap_or(&[]),
                hist_b.map(|s| s.as_slice()).unwrap_or(&[])
            ),
            "savedTracks": merge_saved(
                saved_a.map(|s| s.as_slice()).unwrap_or(&[]),
                saved_b.map(|s| s.as_slice()).unwrap_or(&[])
            ),
            "playlists": merge_playlists(
                local.get("online").and_then(|o| o.get("playlists")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[]),
                remote.get("online").and_then(|o| o.get("playlists")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[])
            ),
            "recentPlays": merge_recent_plays(
                local.get("online").and_then(|o| o.get("recentPlays")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[]),
                remote.get("online").and_then(|o| o.get("recentPlays")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[])
            ),
        },
        "localBookmarks": {
            "folderRoots": merge_roots(
                local.get("localBookmarks").and_then(|o| o.get("folderRoots")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[]),
                remote.get("localBookmarks").and_then(|o| o.get("folderRoots")).and_then(|x| x.as_array()).map(|s| s.as_slice()).unwrap_or(&[])
            ),
        }
    })
}