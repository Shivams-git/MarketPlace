param(
    [string]$Username = "postgres",
    [string]$Database = "makersdb",
    [int]$Port = 5432,
    [string]$Password = ""
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($Password)) {
    $securePassword = Read-Host "PostgreSQL password" -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try {
        $Password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    }
}

$java = Get-Command java -ErrorAction SilentlyContinue
if (-not $java) {
    throw "Java was not found on PATH. Install JDK 17 and ensure java is available on PATH."
}

$env:SPRING_PROFILES_ACTIVE = "postgres"
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:$Port/$Database"
$env:SPRING_DATASOURCE_USERNAME = $Username
$env:SPRING_DATASOURCE_PASSWORD = $Password

Write-Host "Starting the marketplace API with PostgreSQL at localhost:$Port/$Database..."
& .\mvnw.cmd spring-boot:run
