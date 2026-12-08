<#
.SYNOPSIS
  Puts messages in the local dead-letter queues so the administrator screen "Hàng đợi lỗi" has something to show.

.DESCRIPTION
  Local Docker Compose stack only. Uses the RabbitMQ management API with RABBITMQ_USERNAME / RABBITMQ_PASSWORD from .env.

  -Kind Invalid  publishes one user.deleted.v1 event that breaks the contract to the user.events exchange. Every service
                 that consumes account deletion rejects it and parks it in its own dead-letter queue, through the real
                 code path. Replaying it sends it back to the consumer, which parks it again: the cause is not fixed.
  -Kind Fixable  copies one valid user.deleted.v1 event (a random user id that owns no data) straight into the dead-letter
                 queue of each chosen service, marked as failed five times on a database outage. Replaying it lets the
                 service handle it, and the queue empties: the cause is fixed.

.EXAMPLE
  ./scripts/dev/demo-dead-letters.ps1 -Kind Invalid
  ./scripts/dev/demo-dead-letters.ps1 -Kind Fixable -Services content,library
#>
param(
    [ValidateSet('Invalid', 'Fixable')] [string] $Kind = 'Invalid',
    [ValidateSet('access', 'assessment', 'community', 'content', 'game', 'learning', 'library', 'notification')]
    [string[]] $Services = @('content', 'library', 'community', 'game')
)
$ErrorActionPreference = 'Stop'

$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$dotenv = @{}
Get-Content (Join-Path $root '.env') | Where-Object { $_ -match '^\s*([A-Z0-9_]+)\s*=(.*)$' } |
    ForEach-Object { $dotenv[$Matches[1]] = $Matches[2].Trim().Trim('"') }
if (-not $dotenv.RABBITMQ_USERNAME -or -not $dotenv.RABBITMQ_PASSWORD) { throw 'RABBITMQ_USERNAME and RABBITMQ_PASSWORD must be set in .env' }
$port = if ($dotenv.MVP_RABBITMQ_UI_PORT) { $dotenv.MVP_RABBITMQ_UI_PORT } else { '15673' }
$credential = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("$($dotenv.RABBITMQ_USERNAME):$($dotenv.RABBITMQ_PASSWORD)"))
$headers = @{ Authorization = "Basic $credential" }

function Send-Message([string] $exchange, [string] $routingKey, [hashtable] $properties, [string] $payload) {
    $body = @{ properties = $properties; routing_key = $routingKey; payload = $payload; payload_encoding = 'string' } |
        ConvertTo-Json -Depth 6
    $uri = "http://127.0.0.1:$port/api/exchanges/%2F/$([Uri]::EscapeDataString($exchange))/publish"
    $result = Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' -Body $body
    if (-not $result.routed) { throw "RabbitMQ did not route the message to $routingKey" }
}

$eventId = [guid]::NewGuid().ToString()
if ($Kind -eq 'Invalid') {
    # No userId and no occurredAt: every consumer refuses it as a contract violation and parks it without retrying.
    $payload = @{ eventId = $eventId; eventType = 'user.deleted.v1' } | ConvertTo-Json -Compress
    Send-Message 'user.events' 'user.deleted.v1' @{ message_id = $eventId; content_type = 'application/json'; delivery_mode = 2 } $payload
    Write-Host "Published invalid user.deleted.v1 $eventId; each consumer parks it in its *.user-deleted.v1.dlq within seconds."
    return
}

$payload = @{
    eventId = $eventId; eventType = 'user.deleted.v1'
    occurredAt = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ss.fffZ'); userId = [guid]::NewGuid().ToString()
} | ConvertTo-Json -Compress
foreach ($service in $Services) {
    $properties = @{
        message_id = $eventId; content_type = 'application/json'; delivery_mode = 2
        headers = @{ 'x-retry-count' = 5; "x-$service-failure" = 'exhausted after 5 attempts: CannotCreateTransactionException' }
    }
    Send-Message '' "$service.user-deleted.v1.dlq" $properties $payload
    Write-Host "Parked valid user.deleted.v1 $eventId in $service.user-deleted.v1.dlq"
}

