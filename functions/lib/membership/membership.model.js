"use strict";
/**
 * Canonical Membership Domain Model
 */
Object.defineProperty(exports, "__esModule", { value: true });
exports.MembershipStatus = exports.MembershipRole = void 0;
var MembershipRole;
(function (MembershipRole) {
    MembershipRole["OWNER"] = "OWNER";
    MembershipRole["SPECIALIST"] = "SPECIALIST";
    MembershipRole["ASSISTANT"] = "ASSISTANT";
})(MembershipRole || (exports.MembershipRole = MembershipRole = {}));
var MembershipStatus;
(function (MembershipStatus) {
    MembershipStatus["ACTIVE"] = "ACTIVE";
    MembershipStatus["INVITED"] = "INVITED";
    MembershipStatus["SUSPENDED"] = "SUSPENDED";
    MembershipStatus["REVOKED"] = "REVOKED";
})(MembershipStatus || (exports.MembershipStatus = MembershipStatus = {}));
//# sourceMappingURL=membership.model.js.map