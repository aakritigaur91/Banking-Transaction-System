package com.banking.controller;

import com.banking.dao.DashboardDAO;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardDAO dashboardDAO =
            new DashboardDAO();

    @GetMapping("/stats")
    public Map<String, Object> getStats() {

        try {
            return dashboardDAO.getDashboardStats();

        } catch (SQLException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to retrieve dashboard statistics"
            );
        }
    }
}