package com.ttrp.manager.exception;


import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.nio.file.AccessDeniedException;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {


    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationException(MethodArgumentNotValidException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Invalid Arg: Error in request body"
        );

        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String errorName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(errorName, errorMessage);
        });
        problemDetail.setTitle("Validation Error");
        problemDetail.setProperty("validationErrors", errors);
        return problemDetail;
    }



    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(AccessDeniedException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                "Access denied: Not Permitted"
        );
        problemDetail.setTitle("FORBIDDEN");
        return problemDetail;
    }



    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFoundException(NoResourceFoundException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                ex.getMessage()
        );
        problemDetail.setTitle("Resource Not Found");
        problemDetail.setProperty("method", ex.getHttpMethod().name());
        problemDetail.setProperty("path", ex.getResourcePath());
        return problemDetail;
    }



    @ExceptionHandler(FriendRequestException.class)
    public ProblemDetail handleFriendRequestException(FriendRequestException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                ex.getStatus(),
                ex.getMessage()
        );
        problemDetail.setTitle("Friend Request Error");
        return problemDetail;
    }


    @ExceptionHandler(LoginFailedException.class)
    public ProblemDetail handleLoginFailedException(LoginFailedException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED,
                ex.getMessage()
        );
        problemDetail.setTitle("Login Request Error");
        return problemDetail;
    }


    @ExceptionHandler(UserCredentialsAlreadyInUseException.class)
    public ProblemDetail handleUserCredentialsAlreadyInUseException(UserCredentialsAlreadyInUseException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                ex.getErrorMsg()
        );
        problemDetail.setTitle("Registration Request Error");
        return problemDetail;
    }


    @ExceptionHandler(LiveConnectionInviteException.class)
    public ProblemDetail handleLiveConnectionInviteException(LiveConnectionInviteException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                ex.getStatus(),
                ex.getMessage()
        );
        problemDetail.setTitle("Live Connection Invite Error");
        return problemDetail;
    }


    @ExceptionHandler(LiveConnectionException.class)
    public ProblemDetail handleLiveConnectionException(LiveConnectionException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                ex.getStatus(),
                ex.getMessage()
        );
        problemDetail.setTitle("Live Connection Error");
        return problemDetail;
    }



}
