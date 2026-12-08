output "public_ip" {
  description = "Elastic IP of the app host. Point your DNS A record here."
  value       = aws_eip.app.public_ip
}

output "ssh_command" {
  description = "SSH into the app host."
  value       = "ssh ubuntu@${aws_eip.app.public_ip}"
}

output "health_url" {
  description = "Health check once the stack is deployed (until DNS and a real certificate are set up)."
  value       = "https://${aws_eip.app.public_ip}/actuator/health"
}
