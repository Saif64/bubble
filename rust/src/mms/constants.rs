//! MMS and WSP constants (OMA-TS-MMS_ENC §7, WAP-230-WSP Appendix A), matching AOSP's `PduHeaders` and `PduPart`.

pub const CC: u8 = 0x82;
pub const CONTENT_LOCATION: u8 = 0x83;
pub const CONTENT_TYPE: u8 = 0x84;
pub const DATE: u8 = 0x85;
pub const FROM: u8 = 0x89;
pub const MESSAGE_CLASS: u8 = 0x8A;
pub const MESSAGE_ID: u8 = 0x8B;
pub const MESSAGE_TYPE: u8 = 0x8C;
pub const MMS_VERSION: u8 = 0x8D;
pub const MESSAGE_SIZE: u8 = 0x8E;
pub const SUBJECT: u8 = 0x96;
pub const TO: u8 = 0x97;
pub const TRANSACTION_ID: u8 = 0x98;

pub const TYPE_SEND_REQ: u8 = 0x80;
pub const TYPE_NOTIFICATION_IND: u8 = 0x82;
pub const TYPE_RETRIEVE_CONF: u8 = 0x84;

pub const VERSION_1_2: u8 = 0x92;
pub const CLASS_PERSONAL: u8 = 0x80;
pub const ADDRESS_PRESENT: u8 = 0x80;
pub const INSERT_ADDRESS: u8 = 0x81;

// Content-Type parameters and part headers.
pub const P_CHARSET: u8 = 0x81;
pub const P_NAME: u8 = 0x85;
pub const P_FILENAME: u8 = 0x86;
pub const P_TYPE: u8 = 0x89;
pub const P_START: u8 = 0x8A;
pub const P_NAME_V14: u8 = 0x97;
pub const P_FILENAME_V14: u8 = 0x98;
pub const H_CONTENT_LOCATION: u8 = 0x8E;
pub const H_CONTENT_ID: u8 = 0xC0;

pub const MULTIPART_RELATED: &str = "application/vnd.wap.multipart.related";
pub const MULTIPART_MIXED: &str = "application/vnd.wap.multipart.mixed";

/// WSP well-known content types, indexed by their short-integer code.
pub const CONTENT_TYPES: [&str; 83] = [
    "*/*",
    "text/*",
    "text/html",
    "text/plain",
    "text/x-hdml",
    "text/x-ttml",
    "text/x-vCalendar",
    "text/x-vCard",
    "text/vnd.wap.wml",
    "text/vnd.wap.wmlscript",
    "text/vnd.wap.wta-event",
    "multipart/*",
    "multipart/mixed",
    "multipart/form-data",
    "multipart/byteranges",
    "multipart/alternative",
    "application/*",
    "application/java-vm",
    "application/x-www-form-urlencoded",
    "application/x-hdmlc",
    "application/vnd.wap.wmlc",
    "application/vnd.wap.wmlscriptc",
    "application/vnd.wap.wta-eventc",
    "application/vnd.wap.uaprof",
    "application/vnd.wap.wtls-ca-certificate",
    "application/vnd.wap.wtls-user-certificate",
    "application/x-x509-ca-cert",
    "application/x-x509-user-cert",
    "image/*",
    "image/gif",
    "image/jpeg",
    "image/tiff",
    "image/png",
    "image/vnd.wap.wbmp",
    "application/vnd.wap.multipart.*",
    MULTIPART_MIXED,
    "application/vnd.wap.multipart.form-data",
    "application/vnd.wap.multipart.byteranges",
    "application/vnd.wap.multipart.alternative",
    "application/xml",
    "text/xml",
    "application/vnd.wap.wbxml",
    "application/x-x968-cross-cert",
    "application/x-x968-ca-cert",
    "application/x-x968-user-cert",
    "text/vnd.wap.si",
    "application/vnd.wap.sic",
    "text/vnd.wap.sl",
    "application/vnd.wap.slc",
    "text/vnd.wap.co",
    "application/vnd.wap.coc",
    MULTIPART_RELATED,
    "application/vnd.wap.sia",
    "text/vnd.wap.connectivity-xml",
    "application/vnd.wap.connectivity-wbxml",
    "application/pkcs7-mime",
    "application/vnd.wap.hashed-certificate",
    "application/vnd.wap.signed-certificate",
    "application/vnd.wap.cert-response",
    "application/xhtml+xml",
    "application/wml+xml",
    "text/css",
    "application/vnd.wap.mms-message",
    "application/vnd.wap.rollover-certificate",
    "application/vnd.wap.locc+wbxml",
    "application/vnd.wap.loc+xml",
    "application/vnd.syncml.dm+wbxml",
    "application/vnd.syncml.dm+xml",
    "application/vnd.syncml.notification",
    "application/vnd.wap.xhtml+xml",
    "application/vnd.wv.csp.cir",
    "application/vnd.oma.dd+xml",
    "application/vnd.oma.drm.message",
    "application/vnd.oma.drm.content",
    "application/vnd.oma.drm.rights+xml",
    "application/vnd.oma.drm.rights+wbxml",
    "application/vnd.wv.csp+xml",
    "application/vnd.wv.csp+wbxml",
    "application/vnd.syncml.ds.notification",
    "audio/*",
    "video/*",
    "application/vnd.oma.dd2+xml",
    "application/mikey",
];

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn well_known_types_match_aosp() {
        assert_eq!(CONTENT_TYPES[0x03], "text/plain");
        assert_eq!(CONTENT_TYPES[0x1E], "image/jpeg");
        assert_eq!(CONTENT_TYPES[0x20], "image/png");
        assert_eq!(CONTENT_TYPES[0x23], MULTIPART_MIXED);
        assert_eq!(CONTENT_TYPES[0x33], MULTIPART_RELATED);
        assert_eq!(CONTENT_TYPES[0x52], "application/mikey");
    }
}
