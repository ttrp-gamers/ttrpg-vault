package com.ttrp.manager.controller;


import com.ttrp.manager.dto.liveConnectionInvite.LiveConnectionInviteRequest;
import com.ttrp.manager.helper.CurrentUser;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.helper.authentication.annotation.IsRegisteredUser;
import com.ttrp.manager.service.implementation.LiveConnectionInviteService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/live-connection-invites")
@IsRegisteredUser
@AllArgsConstructor
public class LiveConnectionInviteController {

    private final LiveConnectionInviteService liveConnectionInviteService;

    @PostMapping
    public ResponseEntity<?> sendInvite(
            @CurrentUser UserIdentity activeUser,
            @Valid @RequestBody LiveConnectionInviteRequest requestBody
    ) {
        var response = liveConnectionInviteService.sendInvite(activeUser.id(), requestBody.liveConnectionId(), requestBody.receiverId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }


    @PostMapping("/{id}/accept")
    public ResponseEntity<?> acceptInvite(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long id
    ) {
        return liveConnectionInviteService.acceptInvite(id, activeUser.id())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body("Live connection invite not found"));
    }


    @PostMapping("/{id}/deny")
    public ResponseEntity<?> denyInvite(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long id
    ) {
        return liveConnectionInviteService.denyInvite(id, activeUser.id())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body("Live connection invite not found"));
    }


    @DeleteMapping("/{id}")
    public ResponseEntity<?> cancelInvite(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long id
    ) {
        return liveConnectionInviteService.cancelInvite(id, activeUser.id())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body("Live connection invite not found"));
    }


    @GetMapping("/incoming")
    public ResponseEntity<?> listIncoming(
            @CurrentUser UserIdentity activeUser
    ) {
        return ResponseEntity.ok(liveConnectionInviteService.listIncoming(activeUser.id()));
    }


    @GetMapping("/outgoing")
    public ResponseEntity<?> listOutgoing(
            @CurrentUser UserIdentity activeUser
    ) {
        return ResponseEntity.ok(liveConnectionInviteService.listOutgoing(activeUser.id()));
    }
}
