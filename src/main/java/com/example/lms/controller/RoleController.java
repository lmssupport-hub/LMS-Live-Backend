package com.example.lms.controller;

import com.example.lms.config.AuthPrincipal;
import com.example.lms.dto.PackageDto;
import com.example.lms.dto.RoleDto;
import com.example.lms.service.RoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/roles")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
public class RoleController {

    private final RoleService roleService;

    /** Body of PATCH /api/roles/users/{userId}/role. */
    public record ChangeUserRoleRequest(@NotNull(message = "Role is required.") Long roleId) {}

    /** Features/actions THIS admin's package allows. The Role Permission screen is built from this. */
    @GetMapping("/features")
    public ResponseEntity<List<PackageDto.FeatureCatalogEntry>> features(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(roleService.getAvailableCatalog(principal.getId()));
    }

    @PostMapping
    public ResponseEntity<RoleDto.Response> create(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody RoleDto.Request request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleService.createRole(principal.getId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<RoleDto.Response> update(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RoleDto.Request request) {
        return ResponseEntity.ok(roleService.updateRole(principal.getId(), id, request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoleDto.Response> getById(
            @AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id) {
        return ResponseEntity.ok(roleService.getRoleById(principal.getId(), id));
    }

    // Only the logged-in admin's own roles (tenant-scoped)
    @GetMapping
    public ResponseEntity<List<RoleDto.Response>> getAll(@AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(roleService.getAllRoles(principal.getId()));
    }

    // Invite dropdown: this admin's active roles only
    @GetMapping("/active")
    public ResponseEntity<List<RoleDto.Response>> getActive(@AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(roleService.getActiveRoles(principal.getId()));
    }

    /** Users (and pending invites) of one role: the "View users" screen. */
    @GetMapping("/{id}/users")
    public ResponseEntity<List<RoleDto.UserSummary>> users(
            @AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id) {
        return ResponseEntity.ok(roleService.getUsersByRole(principal.getId(), id));
    }

    /** Assign List > Switch Role: moves one user to another role of the same company. */
    @PatchMapping("/users/{userId}/role")
    public ResponseEntity<RoleDto.UserSummary> changeUserRole(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody ChangeUserRoleRequest request) {
        return ResponseEntity.ok(roleService.changeUserRole(principal.getId(), userId, request.roleId()));
    }

    /** Assign List > Remove: deletes the user from the platform (soft delete, same as All Users > Delete). */
    @DeleteMapping("/users/{userId}")
    public ResponseEntity<Void> removeUser(
            @AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long userId) {
        roleService.removeUser(principal.getId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<RoleDto.Response> updateStatus(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RoleDto.StatusUpdateRequest request) {
        return ResponseEntity.ok(roleService.updateStatus(principal.getId(), id, request.getStatus()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id) {
        roleService.deleteRole(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }
}