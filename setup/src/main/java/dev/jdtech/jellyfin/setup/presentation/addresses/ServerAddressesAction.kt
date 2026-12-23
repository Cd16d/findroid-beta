package dev.jdtech.jellyfin.setup.presentation.addresses

import kotlin.uuid.Uuid

sealed interface ServerAddressesAction {
    data class OnServerClick(val addressId: Uuid) : ServerAddressesAction

    data class AddAddress(val address: String) : ServerAddressesAction

    data class DeleteAddress(val addressId: Uuid) : ServerAddressesAction

    data object OnBackClick : ServerAddressesAction
}
