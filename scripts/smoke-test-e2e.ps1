[CmdletBinding()]
param(
    [string]$GatewayUrl = "http://localhost:8080",
    [string]$KeycloakTokenUrl = "http://localhost:8180/realms/scwms/protocol/openid-connect/token",
    [string]$ClientId = "scwms-web",
    [string]$Username = "admin",
    [string]$Password = $env:SCWMS_ADMIN_PASSWORD,
    [int]$TimeoutSec = 20,
    [switch]$SkipDirectHealth
)

$ErrorActionPreference = "Stop"

$script:GatewayBase = $GatewayUrl.TrimEnd("/")
$script:RunTag = Get-Date -Format "yyMMddHHmmss"
$script:Results = New-Object System.Collections.Generic.List[object]
$script:Token = $null
$script:PlainPassword = $null

# Shared entity state across dependent steps
$script:WarehouseId = $null
$script:ItemId = $null
$script:Sku = "SKU-E2E-$($script:RunTag)"
$script:ItemName = "Smoke Test Sensor $($script:RunTag)"
$script:SupplierId = $null
$script:PoId = $null
$script:PoNumber = "PO-$($script:RunTag)"
$script:OrderId = $null
$script:OrderNumber = "ORD-$($script:RunTag)"
$script:ShipmentId = $null
$script:SnapshotId = $null
$script:NotificationId = $null

function Assert-True {
    param(
        [bool]$Condition,
        [string]$Message
    )
    if (-not $Condition) {
        throw "Assertion failed: $Message"
    }
}

function Get-HttpErrorMessage {
    param($ErrorRecord)
    $ex = $ErrorRecord.Exception
    $statusCode = 0
    $body = ""

    if ($null -ne $ex.Response) {
        $statusCode = [int]$ex.Response.StatusCode
    }
    if ($null -ne $ErrorRecord.ErrorDetails -and -not [string]::IsNullOrWhiteSpace($ErrorRecord.ErrorDetails.Message)) {
        $body = $ErrorRecord.ErrorDetails.Message
    } elseif ($null -ne $ex.Response) {
        try {
            $stream = $ex.Response.GetResponseStream()
            if ($null -ne $stream) {
                $reader = New-Object System.IO.StreamReader($stream)
                $body = $reader.ReadToEnd()
                $reader.Close()
            }
        } catch {
            $body = ""
        }
    }

    if ($statusCode -gt 0) {
        if (-not [string]::IsNullOrWhiteSpace($body)) {
            return "HTTP $statusCode - $body"
        }
        return "HTTP $statusCode - $($ex.Message)"
    }
    return $ex.Message
}

function Get-ItemArray {
    param($Value)
    if ($null -eq $Value) {
        return ,([object[]]@())
    }
    return ,([object[]]@($Value))
}

function Invoke-Api {
    param(
        [Parameter(Mandatory = $true)][string]$Method,
        [Parameter(Mandatory = $true)][string]$Url,
        $Body = $null,
        [switch]$NoAuth
    )

    $headers = @{
        "Accept" = "application/json"
    }
    if (-not $NoAuth -and -not [string]::IsNullOrWhiteSpace($script:Token)) {
        $headers["Authorization"] = "Bearer $($script:Token)"
    }

    $params = @{
        Uri        = $Url
        Method     = $Method
        Headers    = $headers
        TimeoutSec = $TimeoutSec
    }

    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $params["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
        $params["ContentType"] = "application/json; charset=utf-8"
    }

    try {
        return Invoke-RestMethod @params
    } catch {
        throw (Get-HttpErrorMessage $_)
    }
}

function Invoke-Step {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][scriptblock]$Action
    )

    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    try {
        $detail = & $Action
        $sw.Stop()
        $detailText = if ($null -ne $detail -and "$detail" -ne "") { " ($detail)" } else { "" }
        Write-Host ("[PASS] {0}{1} [{2} ms]" -f $Name, $detailText, $sw.ElapsedMilliseconds) -ForegroundColor Green
        $script:Results.Add([PSCustomObject]@{
            Step   = $Name
            Status = "PASS"
            Ms     = $sw.ElapsedMilliseconds
            Detail = "$detail"
        })
        return $true
    } catch {
        $sw.Stop()
        $errMsg = $_.Exception.Message
        Write-Host ("[FAIL] {0} [{1} ms] -> {2}" -f $Name, $sw.ElapsedMilliseconds, $errMsg) -ForegroundColor Red
        $script:Results.Add([PSCustomObject]@{
            Step   = $Name
            Status = "FAIL"
            Ms     = $sw.ElapsedMilliseconds
            Detail = $errMsg
        })
        return $false
    }
}

function Read-PlainPassword {
    if (-not [string]::IsNullOrWhiteSpace($Password)) {
        return $Password
    }
    $sec = Read-Host -Prompt "Keycloak password for '$Username'" -AsSecureString
    $ptr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
    try {
        return [System.Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    } finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    }
}

try {
    Write-Host "=== SCWMS E2E Smoke Test (RunTag: $($script:RunTag)) ===" -ForegroundColor Cyan
    Write-Host "Gateway:  $($script:GatewayBase)"
    Write-Host "Keycloak: $KeycloakTokenUrl (client: $ClientId, user: $Username)`n"

    # 1. Actuator Health Checks
    $healthTargets = @(
        @{ Name = "api-gateway"; Url = "$($script:GatewayBase)/actuator/health" }
    )
    if (-not $SkipDirectHealth) {
        $healthTargets += @(
            @{ Name = "procurement-service"; Url = "http://localhost:8081/actuator/health" },
            @{ Name = "warehouse-inventory-service"; Url = "http://localhost:8082/actuator/health" },
            @{ Name = "fulfilment-service"; Url = "http://localhost:8083/actuator/health" },
            @{ Name = "analytics-service"; Url = "http://localhost:8084/actuator/health" },
            @{ Name = "notification-service"; Url = "http://localhost:8085/actuator/health" }
        )
    }

    foreach ($t in $healthTargets) {
        $null = Invoke-Step "Health: $($t.Name)" {
            $h = Invoke-Api -Method "GET" -Url $t.Url -NoAuth
            Assert-True ($h.status -eq "UP") "Expected status=UP, got '$($h.status)'"
            return "status=$($h.status)"
        }
    }

    # 2. Centralized Swagger UI & OpenAPI Docs Proxy
    $null = Invoke-Step "Swagger UI via Gateway" {
        $resp = Invoke-WebRequest -Uri "$($script:GatewayBase)/swagger-ui.html" -UseBasicParsing -TimeoutSec $TimeoutSec
        Assert-True ([int]$resp.StatusCode -eq 200) "Expected HTTP 200, got $($resp.StatusCode)"
        return "HTTP $([int]$resp.StatusCode)"
    }

    foreach ($docName in @("procurement", "inventory", "fulfilment", "notification", "analytics")) {
        $null = Invoke-Step "OpenAPI proxy: $docName" {
            $doc = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/v3/api-docs/$docName" -NoAuth
            Assert-True (-not [string]::IsNullOrWhiteSpace($doc.openapi)) "Missing 'openapi' field"
            Assert-True ($null -ne $doc.paths) "Missing 'paths' field"
            $pathCount = @($doc.paths.PSObject.Properties).Count
            Assert-True ($pathCount -gt 0) "OpenAPI spec has 0 paths"
            return "openapi=$($doc.openapi), paths=$pathCount"
        }
    }

    # 3. Security Negative Check (401 without JWT)
    foreach ($protectedPath in @(
        "/api/warehouses",
        "/api/purchase-orders",
        "/api/orders",
        "/api/analytics/overview",
        "/api/notifications/summary"
    )) {
        $null = Invoke-Step "Unauthenticated 401: $protectedPath" {
            $code = 0
            try {
                $r = Invoke-WebRequest -Uri "$($script:GatewayBase)$protectedPath" -UseBasicParsing -TimeoutSec $TimeoutSec
                $code = [int]$r.StatusCode
            } catch {
                if ($null -ne $_.Exception.Response) {
                    $code = [int]$_.Exception.Response.StatusCode
                } else {
                    throw $_.Exception.Message
                }
            }
            Assert-True ($code -eq 401) "Expected HTTP 401, got HTTP $code"
            return "HTTP 401"
        }
    }

    # 4. Keycloak Token Acquisition
    $script:PlainPassword = Read-PlainPassword
    $authOk = Invoke-Step "Keycloak token ($ClientId / $Username)" {
        $body = @{
            grant_type = "password"
            client_id  = $ClientId
            username   = $Username
            password   = $script:PlainPassword
        }
        try {
            $tokResp = Invoke-RestMethod -Uri $KeycloakTokenUrl -Method Post -ContentType "application/x-www-form-urlencoded" -Body $body -TimeoutSec $TimeoutSec
        } catch {
            throw (Get-HttpErrorMessage $_)
        }
        Assert-True (-not [string]::IsNullOrWhiteSpace($tokResp.access_token)) "access_token missing in Keycloak response"
        $script:Token = $tokResp.access_token
        return "token acquired (expires_in=$($tokResp.expires_in)s)"
    }
    $script:PlainPassword = $null

    if (-not $authOk) {
        throw "Stopping authenticated E2E steps because Keycloak token acquisition failed."
    }

    # 5. Warehouse & Catalog Item
    $null = Invoke-Step "Inventory: Create & verify Warehouse" {
        $wh = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/warehouses" -Body @{
            code          = "WH-$($script:RunTag)"
            name          = "Smoke Test WH $($script:RunTag)"
            location      = "Colombo Zone A"
            capacityUnits = 5000
        }
        Assert-True ($null -ne $wh.id) "Warehouse id is null"
        $fetched = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/warehouses/$($wh.id)"
        Assert-True ($fetched.code -eq "WH-$($script:RunTag)") "Warehouse code mismatch"
        $script:WarehouseId = $wh.id
        return "id=$($wh.id), code=$($wh.code)"
    }

    $null = Invoke-Step "Inventory: Create & verify Catalog Item" {
        $item = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/items" -Body @{
            sku           = $script:Sku
            name          = $script:ItemName
            description   = "Automated E2E smoke test SKU"
            category      = "ELECTRONICS"
            unitOfMeasure = "UNIT"
            reorderLevel  = 5
            unitCost      = 25.00
        }
        Assert-True ($null -ne $item.id) "Item id is null"
        $fetched = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/items/$($item.id)"
        Assert-True ($fetched.sku -eq $script:Sku) "Item SKU mismatch"
        $script:ItemId = $item.id
        return "id=$($item.id), sku=$($item.sku), reorder=5"
    }

    # 6. Supplier & Purchase Order Lifecycle (qty=10)
    $null = Invoke-Step "Procurement: Create Supplier" {
        $sup = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/suppliers" -Body @{
            code         = "SUP-$($script:RunTag)"
            name         = "Smoke Test Supplier $($script:RunTag)"
            contactEmail = "supplier.$($script:RunTag)@example.com"
            phone        = "+94112233445"
            address      = "123 Test Industrial Park, Colombo"
        }
        Assert-True ($null -ne $sup.id) "Supplier id is null"
        $script:SupplierId = $sup.id
        return "id=$($sup.id), code=$($sup.code)"
    }

    $null = Invoke-Step "Procurement: Create -> Submit -> Approve -> Receive PO (qty=10)" {
        Assert-True ($null -ne $script:SupplierId -and $null -ne $script:WarehouseId) "Missing SupplierId or WarehouseId"
        $deliveryDate = (Get-Date).AddDays(7).ToString("yyyy-MM-dd")

        $po = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/purchase-orders" -Body @{
            poNumber             = $script:PoNumber
            supplierId           = $script:SupplierId
            warehouseId          = $script:WarehouseId
            expectedDeliveryDate = $deliveryDate
            currency             = "USD"
            notes                = "E2E smoke test PO"
            lines                = @(
                @{
                    sku         = $script:Sku
                    productName = $script:ItemName
                    orderedQty  = 10
                    unitPrice   = 25.00
                }
            )
        }
        Assert-True ($po.status -eq "DRAFT") "Expected DRAFT, got $($po.status)"
        $script:PoId = $po.id

        $po = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/purchase-orders/$($script:PoId)/submit"
        Assert-True ($po.status -eq "SUBMITTED") "Expected SUBMITTED, got $($po.status)"

        $po = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/purchase-orders/$($script:PoId)/approve"
        Assert-True ($po.status -eq "APPROVED") "Expected APPROVED, got $($po.status)"

        $grn = "GRN-$($script:RunTag)"
        $po = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/purchase-orders/$($script:PoId)/receive" -Body @{
            grnNumber = $grn
            notes     = "E2E full goods receipt"
            lines     = @(
                @{
                    sku         = $script:Sku
                    receivedQty = 10
                }
            )
        }
        Assert-True ($po.status -eq "RECEIVED") "Expected RECEIVED, got $($po.status)"
        $lines = Get-ItemArray $po.lines
        Assert-True ($lines.Count -eq 1 -and [int]$lines[0].receivedQty -eq 10 -and [int]$lines[0].remainingQty -eq 0) "Unexpected PO line receipt state"
        return "po=$($script:PoNumber), grn=$grn, status=$($po.status)"
    }

    $null = Invoke-Step "Inventory: Verify balance after PO receipt (10 onHand / 10 avail)" {
        Assert-True ($null -ne $script:WarehouseId -and $null -ne $script:ItemId) "Missing WarehouseId or ItemId"
        $bal = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/inventory/warehouses/$($script:WarehouseId)/items/$($script:ItemId)"
        Assert-True ([int]$bal.onHandQty -eq 10) "Expected onHandQty=10, got $($bal.onHandQty)"
        Assert-True ([int]$bal.reservedQty -eq 0) "Expected reservedQty=0, got $($bal.reservedQty)"
        Assert-True ([int]$bal.availableQty -eq 10) "Expected availableQty=10, got $($bal.availableQty)"
        Assert-True (-not [bool]$bal.lowStock) "Expected lowStock=false"

        $mvPage = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/stock-movements"
        $mvItems = Get-ItemArray $mvPage.items
        Assert-True ($mvItems.Count -ge 1) "Expected at least 1 stock movement"
        return "onHand=$($bal.onHandQty), avail=$($bal.availableQty), lowStock=$($bal.lowStock)"
    }

    # 7. Fulfilment Lifecycle (qty=6 -> leaves 4 <= reorderLevel 5)
    $null = Invoke-Step "Fulfilment: Create & Reserve Order (qty=6)" {
        Assert-True ($null -ne $script:WarehouseId -and $null -ne $script:ItemId) "Missing WarehouseId or ItemId"
        $ord = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/orders" -Body @{
            orderNumber     = $script:OrderNumber
            customerName    = "Smoke Test Customer"
            customerEmail   = "customer.$($script:RunTag)@example.com"
            shippingAddress = "45 Harbour Road, Colombo 03"
            warehouseId     = $script:WarehouseId
            notes           = "E2E smoke test order"
            lines           = @(
                @{
                    itemId    = $script:ItemId
                    sku       = $script:Sku
                    itemName  = $script:ItemName
                    quantity  = 6
                    unitPrice = 40.00
                }
            )
        }
        Assert-True ($ord.status -eq "PENDING") "Expected PENDING, got $($ord.status)"
        Assert-True ([decimal]$ord.totalAmount -eq [decimal]240.00) "Expected totalAmount=240.00, got $($ord.totalAmount)"
        $script:OrderId = $ord.id

        $ord = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/orders/$($script:OrderId)/reserve"
        Assert-True ($ord.status -eq "RESERVED") "Expected RESERVED, got $($ord.status)"

        $bal = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/inventory/warehouses/$($script:WarehouseId)/items/$($script:ItemId)"
        Assert-True ([int]$bal.onHandQty -eq 10 -and [int]$bal.reservedQty -eq 6 -and [int]$bal.availableQty -eq 4 -and [bool]$bal.lowStock) `
            "Expected onHand=10, reserved=6, avail=4, lowStock=true; got onHand=$($bal.onHandQty), reserved=$($bal.reservedQty), avail=$($bal.availableQty), lowStock=$($bal.lowStock)"
        return "order=$($script:OrderNumber), reserved=6, avail=4"
    }

    $null = Invoke-Step "Fulfilment: Dispatch Order & Deliver Shipment" {
        Assert-True ($null -ne $script:OrderId) "Missing OrderId"
        $shp = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/orders/$($script:OrderId)/dispatch" -Body @{
            shipmentNumber = "SHP-$($script:RunTag)"
            carrier        = "SCWMS Express"
            trackingNumber = "TRK-$($script:RunTag)"
        }
        Assert-True ($shp.status -eq "DISPATCHED" -and $shp.orderId -eq $script:OrderId) "Unexpected shipment dispatch response"
        $script:ShipmentId = $shp.id

        $bal = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/inventory/warehouses/$($script:WarehouseId)/items/$($script:ItemId)"
        Assert-True ([int]$bal.onHandQty -eq 4 -and [int]$bal.reservedQty -eq 0 -and [int]$bal.availableQty -eq 4 -and [bool]$bal.lowStock) `
            "Post-dispatch stock mismatch: onHand=$($bal.onHandQty), reserved=$($bal.reservedQty), avail=$($bal.availableQty), lowStock=$($bal.lowStock)"

        $byOrder = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/shipments/order/$($script:OrderId)"
        Assert-True ($byOrder.id -eq $script:ShipmentId) "Shipment lookup by orderId mismatch"

        $shp = Invoke-Api -Method "PATCH" -Url "$($script:GatewayBase)/api/shipments/$($script:ShipmentId)/status" -Body @{ status = "IN_TRANSIT" }
        Assert-True ($shp.status -eq "IN_TRANSIT") "Expected IN_TRANSIT, got $($shp.status)"

        $shp = Invoke-Api -Method "PATCH" -Url "$($script:GatewayBase)/api/shipments/$($script:ShipmentId)/status" -Body @{ status = "DELIVERED" }
        Assert-True ($shp.status -eq "DELIVERED") "Expected DELIVERED, got $($shp.status)"

        $ordAfter = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/orders/$($script:OrderId)"
        return "shipment=SHP-$($script:RunTag) DELIVERED, orderStatus=$($ordAfter.status), stock=4/0"
    }

    $null = Invoke-Step "Inventory: Low-stock endpoint contains $($script:Sku)" {
        $resp = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/inventory/low-stock"
        $list = if ($null -ne $resp.PSObject.Properties["items"]) { Get-ItemArray $resp.items } else { Get-ItemArray $resp }
        $match = $list | Where-Object { $_.sku -eq $script:Sku } | Select-Object -First 1
        Assert-True ($null -ne $match) "SKU '$($script:Sku)' not found in /api/inventory/low-stock"
        return "lowStockCount=$($list.Count)"
    }

    # 8. Analytics Overview, Snapshot & Alert Sync
    $null = Invoke-Step "Analytics: Live Overview (no degraded services)" {
        $ov = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/analytics/overview"
        $degraded = Get-ItemArray $ov.degradedServices
        Assert-True ([int]$ov.totalWarehouses -ge 1) "Expected totalWarehouses >= 1"
        Assert-True ([int]$ov.activeSkus -ge 1) "Expected activeSkus >= 1"
        Assert-True ([int]$ov.lowStockCount -ge 1) "Expected lowStockCount >= 1"
        Assert-True ($degraded.Count -eq 0) "Degraded services reported: $($degraded -join ', ')"
        return "wh=$($ov.totalWarehouses), skus=$($ov.activeSkus), lowStock=$($ov.lowStockCount), openAlerts=$($ov.openOperationalAlerts)"
    }

    $null = Invoke-Step "Analytics: Capture & verify KPI Snapshot" {
        $label = "E2E Smoke $($script:RunTag)"
        $snap = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/analytics/snapshots" -Body @{
            snapshotLabel = $label
        }
        Assert-True ($null -ne $snap.id -and $snap.snapshotLabel -eq $label) "Snapshot create mismatch"
        $script:SnapshotId = $snap.id

        $snapPage = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/analytics/snapshots?size=50"
        $snapItems = Get-ItemArray $snapPage.items
        $found = $snapItems | Where-Object { $_.id -eq $script:SnapshotId } | Select-Object -First 1
        Assert-True ($null -ne $found) "Captured snapshot '$($script:SnapshotId)' not listed"
        return "id=$($snap.id)"
    }

    $null = Invoke-Step "Analytics: Sync & acknowledge Low-Stock Alert" {
        $synced = Get-ItemArray (Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/analytics/alerts/sync")
        $openPage = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/analytics/alerts?status=OPEN&size=100"
        $openAlerts = Get-ItemArray $openPage.items
        $alert = $openAlerts | Where-Object {
            "$($_.referenceKey)" -like "*$($script:Sku)*" -or
            "$($_.title)" -like "*$($script:Sku)*" -or
            "$($_.message)" -like "*$($script:Sku)*" -or
            "$($_.referenceKey)" -like "*$($script:ItemId)*"
        } | Select-Object -First 1
        Assert-True ($null -ne $alert) "No OPEN alert found for SKU '$($script:Sku)' (synced=$($synced.Count), open=$($openAlerts.Count))"

        $acked = Invoke-Api -Method "PATCH" -Url "$($script:GatewayBase)/api/analytics/alerts/$($alert.id)/acknowledge"
        Assert-True ($acked.status -eq "ACKNOWLEDGED") "Expected ACKNOWLEDGED, got $($acked.status)"
        return "alertId=$($alert.id), status=$($acked.status)"
    }

    # 9. Notification Lifecycle
    $null = Invoke-Step "Notification: Send -> Summary -> List -> Mark Read" {
        $notif = Invoke-Api -Method "POST" -Url "$($script:GatewayBase)/api/notifications" -Body @{
            channel        = "IN_APP"
            eventType      = "E2E_SMOKE_TEST"
            severity       = "INFO"
            recipient      = $Username
            subject        = "E2E Smoke Test $($script:RunTag)"
            body           = "Automated E2E verification for $($script:Sku) (PO $($script:PoNumber) / Order $($script:OrderNumber))."
            sourceService  = "smoke-test-script"
            referenceKey   = "E2E-$($script:RunTag)"
            idempotencyKey = "e2e-notif-$($script:RunTag)"
        }
        Assert-True ($null -ne $notif.id) "Notification id is null"
        Assert-True ($notif.status -ne "FAILED") "Notification status is FAILED: $($notif.errorMessage)"
        $script:NotificationId = $notif.id

        $summary = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/notifications/summary"
        Assert-True ([long]$summary.totalNotifications -ge 1) "Expected totalNotifications >= 1"

        $fetched = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/notifications/$($script:NotificationId)"
        Assert-True ($fetched.id -eq $script:NotificationId) "Notification getById mismatch"

        $listPage = Invoke-Api -Method "GET" -Url "$($script:GatewayBase)/api/notifications?recipient=$Username&size=50"
        $listItems = Get-ItemArray $listPage.items
        $found = $listItems | Where-Object { $_.id -eq $script:NotificationId } | Select-Object -First 1
        Assert-True ($null -ne $found) "Notification '$($script:NotificationId)' not found in list"

        $read = Invoke-Api -Method "PATCH" -Url "$($script:GatewayBase)/api/notifications/$($script:NotificationId)/read"
        Assert-True ($read.status -eq "READ" -and $null -ne $read.readAt) "Expected status=READ with readAt set, got $($read.status)"
        return "id=$($read.id), total=$($summary.totalNotifications), status=$($read.status)"
    }
} catch {
    Write-Host "`n[ABORT] $($_.Exception.Message)" -ForegroundColor Red
} finally {
    $script:PlainPassword = $null
    $passed = @($script:Results | Where-Object { $_.Status -eq "PASS" }).Count
    $failed = @($script:Results | Where-Object { $_.Status -eq "FAIL" }).Count
    $total = $script:Results.Count

    Write-Host "`n=== E2E Smoke Test Summary ===" -ForegroundColor Cyan
    $script:Results | Format-Table Step, Status, Ms -AutoSize
    Write-Host ("Total: {0} | PASS: {1} | FAIL: {2}" -f $total, $passed, $failed) -ForegroundColor ($(if ($failed -eq 0 -and $total -gt 0) { "Green" } else { "Red" }))

    if ($failed -gt 0 -or $total -eq 0) {
        exit 1
    }
    exit 0
}
