package handler

import (
	"net/http"
	"erp/services/api-gateway/internal/grpcclient"
)

type NotifHandler struct{ client *grpcclient.NotifClient }
func NewNotifHandler(c *grpcclient.NotifClient) *NotifHandler { return &NotifHandler{client: c} }

func (h *NotifHandler) Send(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.Send, http.StatusCreated) }
func (h *NotifHandler) List(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.List, "user_id") }
func (h *NotifHandler) UnreadCount(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.UnreadCount, "user_id") }
func (h *NotifHandler) MarkRead(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.MarkRead, http.StatusOK) }

type ReportHandler struct{ client *grpcclient.ReportClient }
func NewReportHandler(c *grpcclient.ReportClient) *ReportHandler { return &ReportHandler{client: c} }

func (h *ReportHandler) Dashboard(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.Dashboard, "org_id") }
func (h *ReportHandler) StockSummary(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.StockSummary, "org_id") }
