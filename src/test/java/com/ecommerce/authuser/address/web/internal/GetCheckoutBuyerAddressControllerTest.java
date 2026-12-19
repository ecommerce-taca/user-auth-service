package com.ecommerce.authuser.address.web.internal;

import com.ecommerce.authuser.address.domain.Address;
import com.ecommerce.authuser.address.repository.AddressRepository;
import com.ecommerce.authuser.user.domain.User;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GetCheckoutBuyerAddressControllerTest {
    @Test void requiresTokenAndScopesAddressToBuyer() {
        AddressRepository repository = mock(AddressRepository.class);
        var controller = new GetCheckoutBuyerAddressController(repository, "secret");
        UUID buyer = UUID.randomUUID(), id = UUID.randomUUID();
        assertEquals(401, controller.get(buyer, id, "wrong", null).getStatusCode().value());
        verifyNoInteractions(repository);
        when(repository.findByIdAndUser_IdAndDeletedAtIsNull(id, buyer)).thenReturn(Optional.empty());
        assertEquals(404, controller.get(buyer, id, "secret", null).getStatusCode().value());
        verify(repository).findByIdAndUser_IdAndDeletedAtIsNull(id, buyer);
    }

    @Test void mapsTwoLevelAddressWithoutInventingDistrict() {
        AddressRepository repository = mock(AddressRepository.class);
        Address address = mock(Address.class);
        User user = mock(User.class);
        UUID buyer = UUID.randomUUID(), id = UUID.randomUUID();
        when(repository.findByIdAndUser_IdAndDeletedAtIsNull(id, buyer)).thenReturn(Optional.of(address));
        when(address.getUser()).thenReturn(user);
        when(user.getEmail()).thenReturn("buyer@example.test");
        when(address.getRecipient()).thenReturn("Buyer");
        var response = new GetCheckoutBuyerAddressController(repository, "secret").get(buyer, id, "secret", "req-1");
        assertEquals(200, response.getStatusCode().value());
        Map<?, ?> data = (Map<?, ?>) response.getBody().get("data");
        Map<?, ?> snapshot = (Map<?, ?>) data.get("address_snapshot");
        assertEquals("Buyer", snapshot.get("recipient_name"));
        assertNull(snapshot.get("district"));
        assertEquals("buyer@example.test", data.get("buyer_email"));
    }
}
