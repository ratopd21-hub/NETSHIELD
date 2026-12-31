use jni::objects::JObject;
use jni::sys::{jboolean, jint, jlong};
use jni::JNIEnv;

pub fn quality_score(rssi: i32, dns_ms: i64, wifi: bool) -> i32 {
    let mut score = if wifi {
        ((rssi + 100) * 2).clamp(0, 100)
    } else {
        35
    };

    if dns_ms < 0 {
        score -= 35;
    } else if dns_ms > 800 {
        score -= 25;
    } else if dns_ms > 300 {
        score -= 12;
    }

    score.clamp(0, 100)
}

#[no_mangle]
pub extern "system" fn Java_dev_netshield_app_MainActivity_nativeQualityScore(
    _env: JNIEnv,
    _this: JObject,
    rssi: jint,
    dns_ms: jlong,
    wifi: jboolean,
) -> jint {
    quality_score(rssi, dns_ms, wifi != 0)
}

#[cfg(test)]
mod tests {
    use super::quality_score;

    #[test]
    fn strong_wifi_and_fast_dns_scores_high() {
        assert_eq!(quality_score(-45, 40, true), 100);
    }

    #[test]
    fn failed_dns_reduces_score() {
        assert_eq!(quality_score(-50, -1, true), 65);
    }

    #[test]
    fn unavailable_wifi_uses_neutral_base() {
        assert_eq!(quality_score(-127, 40, false), 35);
    }
}
