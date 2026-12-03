package com.railcab.config.workspace.application;

/**
 * The counters of the Today page for one user.
 *
 * @param openTodos     the user's own to-dos still open
 * @param openAssigned  open tasks assigned to the user
 * @param overdue       open to-dos and tasks (the user's own or assigned to them) past their due date
 * @param remindersDue  open items (the user's own or assigned to them) whose reminder time has come
 */
public record WorkspaceSummary(long openTodos, long openAssigned, long overdue, long remindersDue) {
}
