package com.example.core

import com.example.network.DistrictOption

/**
 * Verified District Judiciary Punjab district list (IDs match dsj.punjab.gov.pk select#district_id).
 * Dynamically refreshed from GET / whenever the site is reachable.
 */
object PunjabDistricts {
    val defaultList: List<DistrictOption> = listOf(
        DistrictOption(1, "Attock"),
        DistrictOption(2, "Bahawalnagar"),
        DistrictOption(3, "Bahawalpur"),
        DistrictOption(4, "Bhakkar"),
        DistrictOption(5, "Chakwal"),
        DistrictOption(6, "Chiniot"),
        DistrictOption(7, "D.G. Khan"),
        DistrictOption(8, "Faisalabad"),
        DistrictOption(9, "Gujranwala"),
        DistrictOption(10, "Gujrat"),
        DistrictOption(11, "Hafizabad"),
        DistrictOption(12, "Jhang"),
        DistrictOption(13, "Jhelum"),
        DistrictOption(14, "Kasur"),
        DistrictOption(15, "Khanewal"),
        DistrictOption(16, "Khushab"),
        DistrictOption(17, "Lahore"),
        DistrictOption(18, "Layyah"),
        DistrictOption(19, "Lodhran"),
        DistrictOption(20, "Mandi Bahauddin"),
        DistrictOption(21, "Mianwali"),
        DistrictOption(22, "Multan"),
        DistrictOption(23, "Muzaffargarh"),
        DistrictOption(24, "Nankana Sahib"),
        DistrictOption(25, "Narowal"),
        DistrictOption(26, "Okara"),
        DistrictOption(27, "Pakpattan"),
        DistrictOption(28, "Rahim Yar Khan"),
        DistrictOption(29, "Rajanpur"),
        DistrictOption(30, "Rawalpindi"),
        DistrictOption(31, "Sahiwal"),
        DistrictOption(32, "Sargodha"),
        DistrictOption(33, "Sheikhupura"),
        DistrictOption(34, "Sialkot"),
        DistrictOption(35, "Toba Tek Singh"),
        DistrictOption(36, "Vehari"),
    )

    fun nameForId(id: Int): String {
        return defaultList.firstOrNull { it.id == id }?.name ?: "District $id"
    }
}
