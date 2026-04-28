package handler

import (
	"net/http"
	"erp/services/api-gateway/internal/grpcclient"
)

type HRMHandler struct{ client *grpcclient.HRMClient }
func NewHRMHandler(c *grpcclient.HRMClient) *HRMHandler { return &HRMHandler{client: c} }

func (h *HRMHandler) CreateEmployee(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateEmployee, http.StatusCreated) }
func (h *HRMHandler) GetEmployee(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "employees", h.client.GetEmployee) }
func (h *HRMHandler) ListEmployees(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListEmployees, "org_id", "status") }
func (h *HRMHandler) CreateLeave(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateLeave, http.StatusCreated) }
func (h *HRMHandler) ApproveLeave(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "leaves", h.client.ApproveLeave) }
func (h *HRMHandler) RunPayroll(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.RunPayroll, http.StatusCreated) }
func (h *HRMHandler) GetPayroll(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "payroll", h.client.GetPayroll) }
func (h *HRMHandler) ApprovePayroll(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "payroll", h.client.ApprovePayroll) }
func (h *HRMHandler) GetPayslips(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.GetPayslips, "payroll_run_id") }
