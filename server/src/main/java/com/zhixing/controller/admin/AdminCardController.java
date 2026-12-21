package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.Card;
import com.zhixing.entity.CardGroup;
import com.zhixing.security.UserContext;
import com.zhixing.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminCardController {

    private final AdminService adminService;

    @GetMapping("/groups")
    public R<List<Vo.GroupRow>> groups(@RequestParam(required = false) String direction,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) Integer type) {
        return R.ok(adminService.groups(direction, status, type));
    }

    @PostMapping("/groups")
    public R<CardGroup> createGroup(@RequestBody Req.GroupSave req) {
        return R.ok(adminService.saveGroup(UserContext.requireUserId(), null, req));
    }

    @PutMapping("/groups/{id}")
    public R<CardGroup> updateGroup(@PathVariable Long id, @RequestBody Req.GroupSave req) {
        return R.ok(adminService.saveGroup(UserContext.requireUserId(), id, req));
    }

    @PutMapping("/groups/{id}/status")
    public R<Void> groupStatus(@PathVariable Long id, @RequestBody Req.Status req) {
        adminService.setGroupStatus(id, req.getStatus());
        return R.ok();
    }

    @DeleteMapping("/groups/{id}")
    public R<Void> deleteGroup(@PathVariable Long id) {
        adminService.deleteGroup(id);
        return R.ok();
    }

    @GetMapping("/cards")
    public R<List<Card>> cards(@RequestParam(required = false) Long groupId,
                               @RequestParam(required = false) String status,
                               @RequestParam(required = false) String kw,
                               @RequestParam(required = false) Integer type) {
        return R.ok(adminService.cards(groupId, status, kw, type));
    }

    @PostMapping("/cards")
    public R<Card> createCard(@RequestBody Req.CardSave req) {
        return R.ok(adminService.saveCard(UserContext.requireUserId(), null, req));
    }

    @PutMapping("/cards/{id}")
    public R<Card> updateCard(@PathVariable Long id, @RequestBody Req.CardSave req) {
        return R.ok(adminService.saveCard(UserContext.requireUserId(), id, req));
    }

    @PutMapping("/cards/{id}/status")
    public R<Void> cardStatus(@PathVariable Long id, @RequestBody Req.Status req) {
        adminService.setCardStatus(id, req.getStatus());
        return R.ok();
    }

    @DeleteMapping("/cards/{id}")
    public R<Void> deleteCard(@PathVariable Long id) {
        adminService.deleteCard(id);
        return R.ok();
    }

    @PostMapping("/cards/import")
    public R<Vo.ImportResult> importCards(@RequestBody Req.CardImport req) {
        return R.ok(adminService.importCards(req));
    }
}
