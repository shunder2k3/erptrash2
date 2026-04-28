package main

import (
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"

	"erp/services/api-gateway/internal/config"
	"erp/services/api-gateway/internal/grpcclient"
	"erp/services/api-gateway/internal/handler"
	"erp/services/api-gateway/internal/middleware"
)

func main() {
	cfg := config.Load()

	// --- gRPC Clients ---
	authClient, err := grpcclient.NewAuthClient(cfg.AuthGRPCAddr)
	if err != nil {
		log.Fatalf("connect auth-service: %v", err)
	}
	defer authClient.Close()
	log.Printf("connected to auth-service at %s", cfg.AuthGRPCAddr)

	wmsClient, err := grpcclient.NewWMSClient(cfg.WMSGRPCAddr)
	if err != nil {
		log.Fatalf("connect wms-service: %v", err)
	}
	defer wmsClient.Close()
	log.Printf("connected to wms-service at %s", cfg.WMSGRPCAddr)

	scmClient, err := grpcclient.NewSCMClient(cfg.SCMGRPCAddr)
	if err != nil {
		log.Fatalf("connect scm-service: %v", err)
	}
	defer scmClient.Close()
	log.Printf("connected to scm-service at %s", cfg.SCMGRPCAddr)

	finClient, err := grpcclient.NewFinClient(cfg.FinGRPCAddr)
	if err != nil {
		log.Fatalf("connect fin-service: %v", err)
	}
	defer finClient.Close()
	log.Printf("connected to fin-service at %s", cfg.FinGRPCAddr)

	crmClient, err := grpcclient.NewCRMClient(cfg.CRMGRPCAddr)
	if err != nil {
		log.Fatalf("connect crm-service: %v", err)
	}
	defer crmClient.Close()
	log.Printf("connected to crm-service at %s", cfg.CRMGRPCAddr)

	hrmClient, err := grpcclient.NewHRMClient(cfg.HRMGRPCAddr)
	if err != nil {
		log.Fatalf("connect hrm-service: %v", err)
	}
	defer hrmClient.Close()
	log.Printf("connected to hrm-service at %s", cfg.HRMGRPCAddr)

	mfgClient, err := grpcclient.NewMFGClient(cfg.MFGGRPCAddr)
	if err != nil {
		log.Fatalf("connect mfg-service: %v", err)
	}
	defer mfgClient.Close()
	log.Printf("connected to mfg-service at %s", cfg.MFGGRPCAddr)

	pmClient, err := grpcclient.NewPMClient(cfg.PMGRPCAddr)
	if err != nil {
		log.Fatalf("connect pm-service: %v", err)
	}
	defer pmClient.Close()
	log.Printf("connected to pm-service at %s", cfg.PMGRPCAddr)

	notifClient, err := grpcclient.NewNotifClient(cfg.NotifGRPCAddr)
	if err != nil {
		log.Fatalf("connect notif-service: %v", err)
	}
	defer notifClient.Close()
	log.Printf("connected to notif-service at %s", cfg.NotifGRPCAddr)

	reportClient, err := grpcclient.NewReportClient(cfg.ReportGRPCAddr)
	if err != nil {
		log.Fatalf("connect report-service: %v", err)
	}
	defer reportClient.Close()
	log.Printf("connected to report-service at %s", cfg.ReportGRPCAddr)

	// --- Handlers ---
	authHandler := handler.NewAuthHandler(authClient)
	wmsHandler := handler.NewWMSHandler(wmsClient)
	scmHandler := handler.NewSCMHandler(scmClient)
	finHandler := handler.NewFinHandler(finClient)
	crmHandler := handler.NewCRMHandler(crmClient)
	hrmHandler := handler.NewHRMHandler(hrmClient)
	mfgHandler := handler.NewMFGHandler(mfgClient)
	pmHandler := handler.NewPMHandler(pmClient)
	notifHandler := handler.NewNotifHandler(notifClient)
	reportHandler := handler.NewReportHandler(reportClient)

	// --- Router ---
	mux := http.NewServeMux()

	// Public routes (no auth required)
	mux.HandleFunc("POST /api/v1/auth/register", authHandler.Register)
	mux.HandleFunc("POST /api/v1/auth/login", authHandler.Login)
	mux.HandleFunc("POST /api/v1/auth/refresh", authHandler.Refresh)
	mux.HandleFunc("POST /api/v1/auth/logout", authHandler.Logout)

	// Protected routes (auth required)
	protected := http.NewServeMux()
	protected.HandleFunc("GET /api/v1/auth/me", authHandler.Me)

	// --- WMS routes ---
	protected.HandleFunc("POST /api/v1/wms/stock-in", wmsHandler.StockIn)
	protected.HandleFunc("POST /api/v1/wms/stock-out", wmsHandler.StockOut)
	protected.HandleFunc("POST /api/v1/wms/adjust", wmsHandler.AdjustStock)
	protected.HandleFunc("POST /api/v1/wms/reserve", wmsHandler.ReserveStock)
	protected.HandleFunc("POST /api/v1/wms/release", wmsHandler.ReleaseReserve)
	protected.HandleFunc("GET /api/v1/wms/balance", wmsHandler.GetBalance)
	protected.HandleFunc("GET /api/v1/wms/balances", wmsHandler.ListBalances)
	protected.HandleFunc("POST /api/v1/wms/moves/{id}/post", wmsHandler.PostStockMove)

	// --- SCM routes ---
	protected.HandleFunc("POST /api/v1/scm/vendors", scmHandler.CreateVendor)
	protected.HandleFunc("GET /api/v1/scm/vendors/{id}", scmHandler.GetVendor)
	protected.HandleFunc("GET /api/v1/scm/vendors", scmHandler.ListVendors)
	protected.HandleFunc("POST /api/v1/scm/prs", scmHandler.CreatePR)
	protected.HandleFunc("GET /api/v1/scm/prs/{id}", scmHandler.GetPR)
	protected.HandleFunc("GET /api/v1/scm/prs", scmHandler.ListPRs)
	protected.HandleFunc("POST /api/v1/scm/prs/{id}/approve", scmHandler.ApprovePR)
	protected.HandleFunc("POST /api/v1/scm/pos", scmHandler.CreatePO)
	protected.HandleFunc("GET /api/v1/scm/pos/{id}", scmHandler.GetPO)
	protected.HandleFunc("GET /api/v1/scm/pos", scmHandler.ListPOs)
	protected.HandleFunc("POST /api/v1/scm/pos/{id}/approve", scmHandler.ApprovePO)
	protected.HandleFunc("POST /api/v1/scm/grns", scmHandler.CreateGRN)
	protected.HandleFunc("GET /api/v1/scm/grns/{id}", scmHandler.GetGRN)
	protected.HandleFunc("POST /api/v1/scm/grns/{id}/post", scmHandler.PostGRN)
	protected.HandleFunc("POST /api/v1/scm/invoices", scmHandler.CreateVendorInvoice)
	protected.HandleFunc("GET /api/v1/scm/invoices/{id}", scmHandler.GetVendorInvoice)
	protected.HandleFunc("POST /api/v1/scm/invoices/{id}/match", scmHandler.MatchInvoice)

	// --- FIN routes ---
	protected.HandleFunc("POST /api/v1/fin/accounts", finHandler.CreateAccount)
	protected.HandleFunc("GET /api/v1/fin/accounts", finHandler.ListAccounts)
	protected.HandleFunc("POST /api/v1/fin/journal-entries", finHandler.CreateJournalEntry)
	protected.HandleFunc("POST /api/v1/fin/journal-entries/{id}/post", finHandler.PostJournalEntry)
	protected.HandleFunc("GET /api/v1/fin/journal-entries/{id}", finHandler.GetJournalEntry)
	protected.HandleFunc("GET /api/v1/fin/trial-balance", finHandler.GetTrialBalance)
	protected.HandleFunc("POST /api/v1/fin/budget-check", finHandler.CheckBudget)

	// --- CRM routes (Phase 4) ---
	protected.HandleFunc("POST /api/v1/crm/customers", crmHandler.CreateCustomer)
	protected.HandleFunc("GET /api/v1/crm/customers/{id}", crmHandler.GetCustomer)
	protected.HandleFunc("GET /api/v1/crm/customers", crmHandler.ListCustomers)
	protected.HandleFunc("POST /api/v1/crm/credit-check", crmHandler.CreditCheck)
	protected.HandleFunc("POST /api/v1/crm/leads", crmHandler.CreateLead)
	protected.HandleFunc("GET /api/v1/crm/leads/{id}", crmHandler.GetLead)
	protected.HandleFunc("GET /api/v1/crm/leads", crmHandler.ListLeads)
	protected.HandleFunc("POST /api/v1/crm/leads/{id}/stage", crmHandler.UpdateLeadStage)
	protected.HandleFunc("POST /api/v1/crm/sos", crmHandler.CreateSO)
	protected.HandleFunc("GET /api/v1/crm/sos/{id}", crmHandler.GetSO)
	protected.HandleFunc("GET /api/v1/crm/sos", crmHandler.ListSOs)
	protected.HandleFunc("POST /api/v1/crm/sos/{id}/approve", crmHandler.ApproveSO)
	protected.HandleFunc("POST /api/v1/crm/dos", crmHandler.CreateDO)
	protected.HandleFunc("GET /api/v1/crm/dos/{id}", crmHandler.GetDO)
	protected.HandleFunc("POST /api/v1/crm/dos/{id}/ship", crmHandler.ShipDO)
	protected.HandleFunc("POST /api/v1/crm/dos/{id}/deliver", crmHandler.ConfirmDelivery)
	protected.HandleFunc("POST /api/v1/crm/invoices", crmHandler.CreateInvoice)
	protected.HandleFunc("GET /api/v1/crm/invoices/{id}", crmHandler.GetInvoice)
	protected.HandleFunc("POST /api/v1/crm/invoices/{id}/pay", crmHandler.RecordPayment)

	// --- HRM routes (Phase 5) ---
	protected.HandleFunc("POST /api/v1/hrm/employees", hrmHandler.CreateEmployee)
	protected.HandleFunc("GET /api/v1/hrm/employees/{id}", hrmHandler.GetEmployee)
	protected.HandleFunc("GET /api/v1/hrm/employees", hrmHandler.ListEmployees)
	protected.HandleFunc("POST /api/v1/hrm/leaves", hrmHandler.CreateLeave)
	protected.HandleFunc("POST /api/v1/hrm/leaves/{id}/approve", hrmHandler.ApproveLeave)
	protected.HandleFunc("POST /api/v1/hrm/payroll", hrmHandler.RunPayroll)
	protected.HandleFunc("GET /api/v1/hrm/payroll/{id}", hrmHandler.GetPayroll)
	protected.HandleFunc("POST /api/v1/hrm/payroll/{id}/approve", hrmHandler.ApprovePayroll)
	protected.HandleFunc("GET /api/v1/hrm/payslips", hrmHandler.GetPayslips)

	// --- MFG routes (Phase 6) ---
	protected.HandleFunc("POST /api/v1/mfg/boms", mfgHandler.CreateBom)
	protected.HandleFunc("GET /api/v1/mfg/boms/{id}", mfgHandler.GetBom)
	protected.HandleFunc("POST /api/v1/mfg/mos", mfgHandler.CreateMO)
	protected.HandleFunc("GET /api/v1/mfg/mos/{id}", mfgHandler.GetMO)
	protected.HandleFunc("GET /api/v1/mfg/mos", mfgHandler.ListMOs)
	protected.HandleFunc("POST /api/v1/mfg/mos/{id}/start", mfgHandler.StartMO)
	protected.HandleFunc("POST /api/v1/mfg/mos/{id}/complete", mfgHandler.CompleteMO)
	protected.HandleFunc("POST /api/v1/mfg/qc", mfgHandler.CreateQC)

	// --- PM routes (Phase 6) ---
	protected.HandleFunc("POST /api/v1/pm/projects", pmHandler.CreateProject)
	protected.HandleFunc("GET /api/v1/pm/projects/{id}", pmHandler.GetProject)
	protected.HandleFunc("GET /api/v1/pm/projects", pmHandler.ListProjects)
	protected.HandleFunc("POST /api/v1/pm/timesheets", pmHandler.LogTime)
	protected.HandleFunc("GET /api/v1/pm/timesheets", pmHandler.ListTimesheets)

	// --- Notification routes (Phase 7) ---
	protected.HandleFunc("POST /api/v1/notifications/send", notifHandler.Send)
	protected.HandleFunc("GET /api/v1/notifications", notifHandler.List)
	protected.HandleFunc("GET /api/v1/notifications/unread", notifHandler.UnreadCount)
	protected.HandleFunc("POST /api/v1/notifications/read", notifHandler.MarkRead)

	// --- Report routes (Phase 7) ---
	protected.HandleFunc("GET /api/v1/reports/dashboard", reportHandler.Dashboard)
	protected.HandleFunc("GET /api/v1/reports/stock-summary", reportHandler.StockSummary)

	// Health check
	mux.HandleFunc("GET /health", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Write([]byte(`{"status":"ok"}`))
	})

	// Apply auth middleware to protected routes
	authMw := middleware.Auth(authClient)
	mux.Handle("/api/v1/", authMw(protected))

	// Apply global middleware: CORS → RateLimit → Logging → Handler
	var h http.Handler = mux
	h = middleware.Logging(h)
	h = middleware.RateLimit(100)(h)
	h = middleware.CORS(h)

	// --- Start HTTP server ---
	server := &http.Server{
		Addr:    ":" + cfg.HTTPPort,
		Handler: h,
	}

	go func() {
		log.Printf("api-gateway listening on :%s", cfg.HTTPPort)
		if err := server.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			log.Fatalf("http serve: %v", err)
		}
	}()

	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit
	log.Println("shutting down api-gateway...")
}
