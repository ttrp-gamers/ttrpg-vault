package com.ttrp.manager.controller;

import com.ttrp.manager.dto.token.TokenImageResponse;
import com.ttrp.manager.helper.CurrentUser;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.helper.authentication.annotation.IsRegisteredUser;
import com.ttrp.manager.service.implementation.TokenImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/token-images")
@IsRegisteredUser
@RequiredArgsConstructor
public class TokenImageController {

    private final TokenImageService tokenImageService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TokenImageResponse> upload(
            @CurrentUser UserIdentity activeUser,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(new TokenImageResponse(tokenImageService.store(file, activeUser.id())));
    }
}
